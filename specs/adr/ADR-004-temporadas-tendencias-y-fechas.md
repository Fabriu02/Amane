# ADR-004: Definición de temporada actual, tendencias, fechas y zonas horarias

- **Estado:** Aceptado
- **Fecha:** 2026-12-23
- **Fase SDD:** Fase 1 — Arquitectura (SDD II)
- **Relacionado con:** [ADR-001](./ADR-001-fuente-externa-catalogo.md), [ADR-003](./ADR-003-cache-sincronizacion-y-resiliencia.md)
- **Requisitos trazables:** `F-NOT-001`, `F-REC-001`, `RN-012`, `RN-020`, `RN-029`, `RN-032`, `RN-033`, `RN-037`, `RN-041`

---

## 1. Contexto

Amane expone un feed de novedades con tendencias y destacados de temporada (`F-NOT-001`), utiliza tendencias para el *cold start* del motor de afinidad (`F-REC-001`, `RN-037`) y aplica reglas de negocio dependientes del tiempo (enfriamiento de 24 h en `RN-029`, período de gracia de 30 días en `RN-020` y cuotas diarias anti-spam en `RN-032..033`). Adicionalmente, los metadatos de anime frecuentemente contienen fechas de estreno parciales y deben alinearse con el calendario de emisión japonés.

---

## 2. Decisión

### 2.1 Definición canónica de "Temporada Actual"
Las temporadas de anime siguen el estándar trimestral de la industria japonesa y de AniList, evaluado en zona horaria **`Asia/Tokyo` (JST, UTC+9)**:
- `WINTER`: Enero – Marzo (`01/01` – `31/03`)
- `SPRING`: Abril – Junio (`01/04` – `30/06`)
- `SUMMER`: Julio – Septiembre (`01/07` – `30/09`)
- `FALL`: Octubre – Diciembre (`01/10` – `31/12`)

### 2.2 Definición de "Tendencias" y "Destacados de Temporada"
Se separa la definición de negocio (en el puerto `AnimeCatalogPort`) de su resolución por adaptador:

1. **Tendencias globales (`TRENDING`):**
   - *Definición de negocio:* top **20** obras de anime con mayor impulso reciente de actividad comunitaria en el corto plazo, filtradas estrictamente a los 5 formatos canónicos (`RN-041`: `TV`, `MOVIE`, `OVA`, `ONA`, `SPECIAL`) y excluyendo contenido adulto (`isAdult = false`).
   - *Resolución V1.0 (AniList):* consulta GraphQL con `type: ANIME`, `isAdult: false`, `format_in: [TV, TV_SHORT, MOVIE, OVA, ONA, SPECIAL]`, `sort: [TRENDING_DESC, POPULARITY_DESC]`, `perPage: 20`. Cacheada **1 hora** en Caffeine L1 (`ADR-003`).
   - *Fallback con AniList caído (`ADR-003`):* sirve el último snapshot cacheado válido (*stale-if-error*); en arranque en frío sin snapshot, ordena el catálogo local en PostgreSQL por actividad reciente en Amane (entradas `AnimeEntry` creadas/actualizadas en los últimos 7 días), desempatando por `global_score DESC`.
   - *Uso en negocio:* alimenta la sección *Tendencias* (`F-NOT-001`) y el *cold start* del motor de afinidad (`RN-037`).

2. **Destacados de la temporada actual (`SEASONAL`):**
   - *Definición:* top **20** obras pertenecientes a `(seasonActual, yearActual)` ordenadas por `POPULARITY_DESC` (con soporte opcional para `SCORE_DESC`), aplicando los mismos filtros (`RN-041` e `isAdult = false`) y caché L1 de **1 hora**.

3. **Evolución planificada — Top Comunitario de Amane (Fase 4):**
   - Cuando la comunidad alcance masa crítica, Amane incorporará un ranking propio (**Top Amane**) calculado a partir de `AnimeEntry.puntuacion` de los usuarios internos.
   - Para evitar sesgos con pocos votos, se aplicará **ponderación bayesiana (*Bayesian Shrinkage*)** análoga a `RN-012` (`indiceRewatch`), ponderando el promedio interno de la obra contra la media global de Amane y un umbral de regularización $C$.
   - El modelo de datos (Fase 1) dejará preparada esta métrica sin bloquear el lanzamiento de V1.0.

### 2.3 Estándar de fechas, zonas horarias y ventanas temporales
- **Persistencia e intercambio 100% en UTC:**
  - PostgreSQL: `TIMESTAMPTZ` para instantes y `DATE` para fechas calendario exactas.
  - Java: `java.time.Instant` y `java.time.LocalDate`.
  - Contratos JSON/OpenAPI: **ISO-8601 en UTC** con sufijo `Z` (ej. `2026-12-23T17:21:00Z`). La conversión a hora local es responsabilidad exclusiva del cliente (UI / Bot).
- **Fechas parciales de estreno de anime:**
  - Se modelan en campos separados para evitar fechas ficticias (`01/01`): `season` (`WINTER|SPRING|SUMMER|FALL`, nullable), `season_year` (`SMALLINT`, nullable) y `start_date` (`DATE`, nullable solo cuando existe fecha completa confirmada).
- **Ventanas de negocio determinísticas (UTC):**
  - Enfriamiento de rechazo de amistad (`RN-029`): exactamente **24 horas** desde `rejected_at`.
  - Período de gracia de eliminación de cuenta (`RN-020`): exactamente **30 días** desde la solicitud.
  - Cuotas diarias anti-spam (`RN-032`: 25 solicitudes/día; `RN-033`: 60 recomendaciones/día): **ventana deslizante de 24 horas** (`now() - 24h` en UTC), evitando abusos en el borde de medianoche y eliminando ambigüedades por zona horaria del usuario.

---

## 3. Consecuencias

### Positivas
- Alineación exacta entre temporadas calculadas por Amane y los datos de emisión de AniList/Japón.
- Cero ambigüedades por zonas horarias en cuotas diarias, cooldowns y expiraciones GDPR.
- Camino claro y estadísticamente robusto (bayesiano) para introducir el Top Comunitario propio de Amane en Fase 4.

### Trade-offs asumidos
- En V1.0 las tendencias dependen del pulso global de la fuente externa hasta que la comunidad interna de Amane tenga volumen suficiente para su propio Top comunitario.
