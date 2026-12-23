# ADR-003: Estrategia de caché, sincronización acotada, rate limiting y resiliencia del catálogo externo

- **Estado:** Aceptado
- **Fecha:** 2026-12-23
- **Fase SDD:** Fase 1 — Arquitectura (SDD II)
- **Relacionado con:** [ADR-001](./ADR-001-fuente-externa-catalogo.md), [ADR-002](./ADR-002-mapeo-ids-y-migracion-catalogo.md)
- **Requisitos trazables:** `F-TRK-001`, `F-NOT-001`, `F-REC-001`, `RN-039`, `RN-040`, `RN-041`

---

## 1. Contexto

Amane consume **AniList GraphQL API v2** (`ADR-001`), que impone un límite estricto por IP (90 req/min nominales, potencialmente reducido hacia ~30 req/min bajo carga) y prohíbe el *data hoarding* masivo. Al mismo tiempo, el proyecto se despliega inicialmente en **una sola instancia de backend (Spring Boot + PostgreSQL)** sin requerir infraestructura distribuida.

Es necesario definir cómo cachear el catálogo, mantener frescos los estrenos y secuelas (`F-NOT-001`, `RN-039..040`), respetar las cuotas de AniList y evitar que una caída externa interrumpa las operaciones diarias del tracker y del módulo social.

---

## 2. Decisión

### 2.1 Caché en dos niveles optimizada para single-instance
- **Nivel 1 (L1 — Caffeine en memoria JVM vía Spring `CacheManager`):**
  - Cachea consultas efímeras de alta repetición sin requerir Redis ni infraestructura extra.
  - `animeSearchCache` (`q + formato + página`): TTL **15 minutos**, `maximumSize = 2.000` entradas (cota estricta de memoria RAM para servidores chicos).
  - `trendingSeasonCache` (tendencias y temporada actual): TTL **1 hora**, `maximumSize = 50` entradas.
  - Al abstraerse detrás de Spring `CacheManager`, una eventual migración futura a Redis no requiere cambios en la lógica de negocio.
- **Nivel 2 (L2 — PostgreSQL persistente, *read-through*):**
  - Almacena las fichas de `Anime` consultadas o incorporadas a listas de usuarios junto con `last_synced_at`.
  - **TTL de frescura según estado de emisión:**
    - `AIRING`: **6 horas** (cubre avance de episodios y emisión abierta `RN-039..040`).
    - `NOT_YET_AIRED`: **24 horas** (detecta transición a `AIRING` para `F-NOT-001`).
    - `FINISHED`: **7 días** (actualiza puntuación global y nuevas relaciones de secuelas).

### 2.2 Sincronización acotada (sin *data hoarding*)
- **Por demanda:** una obra ingresa a PostgreSQL cuando un usuario la busca/visualiza o la agrega a su lista.
- **Jobs programados acotados:**
  1. Refresco periódico exclusivo de obras `AIRING` y `NOT_YET_AIRED` que tengan al menos una `AnimeEntry` activa.
  2. Revisión espaciada en lotes pequeños de obras `FINISHED` presentes en listas de usuarios para detectar nuevas secuelas/películas/spin-offs (`F-NOT-001`).
  3. Actualización de tendencias y temporada actual cada **1 hora** (1–2 queries GraphQL).

### 2.3 Rate limiting saliente hacia AniList
- **Tope propio en `AniListCatalogAdapter`:** máximo **25 req/min** (token bucket), operando por debajo del piso degradado (~30 req/min) reportado para AniList.
- **Priorización por headers:** el adaptador inspecciona `X-RateLimit-Remaining` y `Retry-After`. Si `X-RateLimit-Remaining <= 5`, los jobs en background se pausan automáticamente y la cuota restante se reserva para búsquedas interactivas de usuarios.
- **Protección en cliente (`F-TRK-001`):** debounce de **400–500 ms** y mínimo **3 caracteres** antes de consultar búsqueda.

### 2.4 Patrones de resiliencia (`Resilience4j`)
Aplicados exclusivamente en el adaptador `AniListCatalogAdapter`:
- **Timeouts:** `connectTimeout = 3s`, `readTimeout = 5s`, timeout total de operación = `6s`.
- **Retry:** máximo **2 reintentos** con backoff exponencial + jitter (`500ms`, `1.5s`) **únicamente** ante errores transitorios de red o `HTTP 5xx`. Nunca reintentar en bucle sobre `HTTP 429` (se respeta `Retry-After`) ni `HTTP 4xx`.
- **Circuit Breaker:** ventana deslizante de 10 llamadas; umbral de apertura >= **50%** de fallos; estado `OPEN` durante **60 segundos** (alineado al bloqueo de 1 minuto de AniList); transición a `HALF_OPEN` con 2 llamadas de prueba.
- **Degradación controlada (Fallback):**
  - **Listas, progreso `+1`, social, buzón y notas:** 100% disponibles (leen exclusivamente de PostgreSQL).
  - **Fichas con TTL vencido (*stale-if-error*):** si AniList falla, se sirve la ficha almacenada en PostgreSQL.
  - **Búsqueda (`F-TRK-001`) con circuito abierto o timeout:** fallback automático a búsqueda local sobre el catálogo ya cacheado en PostgreSQL, devolviendo `catalogDegraded: true` para informar discretamente en la UI.

---

## 3. Alternativas evaluadas y descartadas

| Alternativa | Motivo de descarte |
| :--- | :--- |
| **Solo PostgreSQL (sin L1)** | Incrementa innecesariamente llamadas repetidas a AniList para búsquedas frecuentes y tendencias. |
| **Redis (L1 distribuido) desde V1.0** | Introduce costo operativo y un servicio adicional innecesario para un despliegue single-instance de proyecto personal. |

---

## 4. Consecuencias

### Positivas
- Despliegue mínimo y económico: solo **1 instancia Spring Boot + 1 PostgreSQL**.
- Resiliencia real: el tracker y el módulo social siguen funcionando sin interrupciones aunque AniList caiga o limite tráfico.
- Protección explícita de RAM en servidores chicos gracias al límite `maximumSize` de Caffeine.

### Trade-offs asumidos
- La caché L1 (búsquedas/tendencias) no se comparte entre múltiples nodos si en el futuro se escala horizontalmente (mitigado por el uso de Spring `CacheManager`, intercambiable por Redis vía configuración).
- Durante una caída total de AniList, las búsquedas solo encuentran obras previamente cacheadas en PostgreSQL (`catalogDegraded: true`).
