# ADR-009: Top Comunitario de Amane, detección idempotente de secuelas, observabilidad de afinidad e i18n (Fase 4)

- **Estado:** Aceptado
- **Fecha:** 2026-12-27
- **Fase SDD:** Fase 4 — Descubrimiento, Novedades y Métricas
- **Relacionado con:** [ADR-003](./ADR-003-cache-sincronizacion-y-resiliencia.md), [ADR-004](./ADR-004-temporadas-tendencias-y-fechas.md), [ADR-005](./ADR-005-modelo-datos-postgresql-3nf.md), [ADR-008](./ADR-008-versionado-api-y-estrategia-testing.md)
- **Requisitos trazables:** `F-REC-001`, `F-NOT-001`, `F-NTF-001..002`, `RN-010`, `RN-012`, `RN-017..019`, `RN-036..038`, `RN-041`, `RN-043`

---

## 1. Contexto

Con el núcleo backend (Fase 2) y la interfaz web V1.0 (Fase 3) operativos, la Fase 4 aborda la maduración de los componentes inteligentes y comunitarios previstos en el roadmap:
1. Activar el **Top Comunitario de Amane** sobre las columnas `amane_score` y `amane_score_count` reservadas en `anime_metrics` (`ADR-004`, `ADR-005`).
2. Formalizar el mecanismo automático de detección de secuelas y evitar notificaciones duplicadas en ciclos sucesivos de sincronización (`F-NOT-001`, `RN-017`, `RN-043`).
3. Afinar la señal de calidad y diversidad del motor de afinidad e instrumentar métricas operativas (`F-REC-001`, `RN-036..038`).
4. Incorporar localización bilingüe (`es` / `en`) y preferencia de visualización de títulos (`ROMAJI` / `ENGLISH`).

---

## 2. Decisión

### 2.1 Top Comunitario de Amane mediante Ponderación Bayesiana ($C = 10$)
- **Fórmula (*Bayesian Shrinkage*):**
  $$\text{amaneScore} = \frac{v \cdot R_{\text{anime}} + C \cdot M_{\text{global}}}{v + C}$$
  donde $v$ es la cantidad de calificaciones internas válidas (`1..10`) de usuarios `ACTIVE` en `anime_entries`, $R_{\text{anime}}$ es el promedio aritmético de la obra en Amane, $M_{\text{global}}$ es la media global de calificaciones en la plataforma, y **$C = 10$** es el umbral de regularización bayesiana.
- **Reglas de borde y etiquetas de confianza:**
  - Si $v = 0$, `amane_score` es `NULL` (sin datos internos).
  - Si $0 < v < 10$, se expone con `confidenceLabel = IN_CALIBRATION`.
  - Si $v \ge 10$, se expone con `confidenceLabel = REPRESENTATIVE_SAMPLE`.
- **Cálculo y exposición aditiva en `/api/v1` (`ADR-008`):**
  - `BayesianMetricsJob` recalcula cada 6 horas en un mismo pase tanto `rewatch_index` ($C = 15$, `RN-012`) como `amane_score` ($C = 10$).
  - Se expone públicamente (`GUEST` + `ACTIVE`) el endpoint **`GET /api/v1/catalog/top`** (filtrable opcionalmente por `format` de `RN-041` y `limit` hasta 50, cacheado 1 hora en Caffeine L1 `trendingSeasonCache`) y el objeto aditivo `amaneMetric` en `AnimeDetail`.

### 2.2 Detección automática de secuelas e idempotencia estricta (`sequel_alert_deliveries`)
- Dado que AniList GraphQL API v2 no provee webhooks push hacia terceros, la detección opera mediante **polling acotado** dentro de `CatalogSyncJob` sobre obras con seguidores activos en Amane (`ADR-003`).
- Para garantizar **cero notificaciones duplicadas** sin acoplar la deduplicación al texto o URL de `notifications`, la migración Flyway `V002` introduce la tabla en 3FN estricta:
  - `sequel_alert_deliveries (user_id UUID, sequel_anime_id UUID, alert_stage VARCHAR(16), notified_at TIMESTAMPTZ, PRIMARY KEY (user_id, sequel_anime_id, alert_stage))` con `alert_stage IN ('ANNOUNCED', 'AIRING')` y `ON DELETE CASCADE` hacia `users` y `animes`.
- **Disparo en dos etapas clave:**
  1. `ANNOUNCED`: cuando una obra seguida registra una relación `SEQUEL`, `SPIN_OFF` o `SIDE_STORY` multiformato (`RN-043`) aún no notificada al seguidor.
  2. `AIRING`: cuando dicha secuela transiciona a `airing_status = 'AIRING'`.
- Cada alerta nueva persiste la fila en `sequel_alert_deliveries` y emite `SEQUEL_AIRING_ALERT` vía `NotificationService` (In-App obligatorio `RN-017` + email asíncrono `AFTER_COMMIT` solo si `email_sequels = true`, `RN-018..019`).

### 2.3 Afinamiento y observabilidad del Motor de Afinidad (`Micrometer`)
- **Señal de calidad comunitaria híbrida (15%):** manteniendo intacta la ponderación `60% géneros / 25% estudios / 15% calidad` (`RN-036`), cuando un candidato alcanza muestra representativa interna (`amane_score_count >= 10`), el componente del 15% utiliza `amane_score`; en caso contrario hace fallback transparente a `global_score`.
- **Diversificación por estudio:** al ordenar el ranking final, se limita a un máximo de **2 obras consecutivas del mismo estudio** (reubicando excedentes posiciones más abajo) para evitar que un único estudio monopolice toda la grilla de descubrimiento.
- **Observabilidad (`Spring Boot Actuator` / `Micrometer`):**
  - Contador `amane.discovery.requests` etiquetado con `cold_start=true|false` y `lang=es|en`.
  - Timer `amane.discovery.latency` midiendo el tiempo de resolución del motor.

### 2.4 Internacionalización (`i18n`) y preferencia de títulos
- **Idiomas soportados en Fase 4:** **Español (`es`, por defecto)** e **Inglés (`en`)**.
- **Backend:** `GET /api/v1/me/discovery` respeta la cabecera estándar `Accept-Language` (`es` / `en`) para generar las frases explicativas naturales (`RN-037`) en el idioma solicitado sin tecnicismos ni números.
- **Títulos multi-idioma:** `AnimeSummary` expone de forma aditiva `englishTitle` (extraído de `anime_titles` con `title_type = 'ENGLISH'`), permitiendo al usuario alternar en la UI entre título **Romaji/Canónico** e **Inglés** sin round-trips adicionales.

---

## 3. Consecuencias

- **Positivas:** evolución 100% aditiva sobre `/api/v1` sin romper contratos existentes (`ADR-008`); deduplicación exacta garantizada por clave primaria compuesta en PostgreSQL; independencia progresiva del score externo a medida que crece la comunidad de Amane.
- **Trade-offs asumidos:** agrega una tabla ligera de control (`sequel_alert_deliveries`), que también se limpia automáticamente por `ON DELETE CASCADE` ante purgas GDPR (`RN-022`).
