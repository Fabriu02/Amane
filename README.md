# Amane

<p align="center">
  <strong><a href="#english">English</a></strong> &nbsp;·&nbsp; <strong><a href="#español">Español</a></strong>
</p>

<p align="center">
  <a href="./specs/requirements.md"><img src="https://img.shields.io/badge/Methodology-Spec--Driven%20Development%20(SDD)-8A2BE2" alt="SDD"></a>
  <a href="./specs/architect.md"><img src="https://img.shields.io/badge/Status-V2.1%20Complete%20(Phases%200--6)-brightgreen" alt="Status"></a>
  <a href="https://www.java.com"><img src="https://img.shields.io/badge/Backend-Java%2021%20%2F%20Spring%20Boot%203.4-orange" alt="Java 21 / Spring Boot 3.4"></a>
  <a href="./frontend/package.json"><img src="https://img.shields.io/badge/Frontend-React%2019%20%2F%20TypeScript%20%2F%20Vite-61DAFB" alt="React 19 / TypeScript"></a>
  <a href="./discord-bot/package.json"><img src="https://img.shields.io/badge/Discord%20Bot-Node.js%2022%20%2F%20discord.js%20v14-5865F2" alt="Discord Bot Node.js 22 / discord.js v14"></a>
  <a href="./specs/openapi.yaml"><img src="https://img.shields.io/badge/Architecture-Hexagonal%20%2F%20API--First-success" alt="Hexagonal / API-First"></a>
</p>

---

<a id="english"></a>
## English

> **A minimalist multi-client anime tracker focused on discovery, direct friend-to-friend recommendations, automated sequel alerts, and seamless MyAnimeList interoperability.**

### About Amane

**Amane** draws inspiration from lightweight, direct tools like *Trackma*, while solving one of the biggest gaps in the community: **content discovery and close-circle recommendations across Web and Discord**.

#### What problem does it solve?
- **Visual and cognitive overload:** Traditional massive platforms (MyAnimeList, AniList) are packed with public forums, feeds, and social noise that get in the way of the primary goal: *quickly updating what you are watching and knowing what to watch next*.
- **Recommendations lost in chat:** When a friend recommends an anime on WhatsApp or Discord, the message gets buried in chat history. Amane introduces a dedicated, actionable inbox in your profile (and direct `/recomendar` slash integration on Discord) to receive friend suggestions and move them to your `Plan to Watch` list in one click.

---

### Core Pillars & Features

#### 1. Minimalist & Fast Tracker
- Canonical watch statuses: `PLANNING`, `WATCHING`, `COMPLETED`, `ON_HOLD`, and `DROPPED`.
- Instant episode progress updates (`+1`, `-1`, inline numeric input) with full support for open-ended airing anime and all 5 canonical formats (`TV`, `MOVIE`, `OVA`, `ONA`, `SPECIAL`).
- Live L2-first autocomplete, genre filtering across catalog and lists, personal rating (1–10 scale), and configurable privacy for lists and personal notes (`PUBLIC`, `FRIENDS_ONLY`, `PRIVATE`).

#### 2. Rewatch System & Community Bayesian Metrics
- **Rewatch counter:** Tracks how many times you have rewatched your favorite series (`rewatchCount`).
- **Community Rewatchability Index & Amane Top:** Regularized metrics via *Bayesian Shrinkage* ($C = 15$ for rewatchability, $C = 10$ for the Amane Community Top).

#### 3. Social Circle & Recommendation Inbox
- Consensual bilateral friendships with anti-spam quotas, 24h rejection cooldown, and silent user blocking (`404`).
- Direct friend recommendations with a personal note (*"You have to watch this for the animation"*).
- One-click acceptance directly into your personal list without duplicates.

#### 4. Explainable Affinity Discovery Engine
- Automatic suggestions weighted by your highest-rated genres (60%), animation studios (25%), and community/catalog rating (15%).
- **Bilingual (`ES`/`EN`) natural-language explainability:** Every suggestion explains *why* it is recommended without cryptic numbers.

#### 5. Smart News & Idempotent Sequel Feed
- Automatic idempotent alerts (`ANNOUNCED` and `AIRING` stages) when new seasons, movies, OVAs, or spin-offs of franchises you follow are detected.
- Global trending titles and current seasonal highlights (JST calendar).

#### 6. Ecosystem V2.0: Official Discord Bot & MyAnimeList Migration
- **Official Multi-Client Discord Bot (`./discord-bot`):** 9 localized (`ES`/`en-US`) Slash commands with *Rich Embeds* — `/ayuda` (`/help`), `/vincular`, `/viendo` (list + `+1` progress with autocomplete), `/perfil` (`/profile` V2.1 analytics, Top 5 Favorites & friend `%` taste compatibility), `/anime` (public `GUEST` catalog card with cover, Bayesian/Global scores, rewatch index & top IMDb episode), `/recomendar`, `/buzon` (`/inbox` accept/dismiss), `/descubrir` (`/discover` affinity suggestions), and `/novedades` — authenticating via OAuth2 M2M (`client_credentials`, `ROLE_DISCORD_BOT`) + single-use SHA-256 link codes (`AMN-XXXXXX`, 10-minute TTL) and enforcing ephemeral privacy (`ephemeral: true`) by default in shared servers (`ADR-010`).
- **Bidirectional MyAnimeList Import & Export (`ADR-011`):** Import `.xml`, `.xml.gz` (streaming anti-XXE & anti-gzip-bomb), or portable `.json` lists with L2-first lookup, batched AniList GraphQL `idMal_in` resolution (≤50 IDs/request within the 25 req/min budget), `UNLINKED` stub fallback so zero entries are lost, `SKIP`/`OVERWRITE` conflict policies, automatic `RN-004`/`RN-040` adaptation reporting (`MalImportReport`), and full `mal-xml` / `mal-json` export.

#### 7. Experience V2.1: IMDb-Style Episode Ratings & Advanced Profile Analytics
- **Hybrid Episode Catalog & IMDb / SeriesGraph Heatmap (`ADR-012`):** On-demand episode metadata via Jikan REST v4 (`malId`) with `Bucket4j` + `Resilience4j` and deterministic local fallback (`V004`), displaying official titles, air dates, `Filler` / `Recap` badges, interactive color-coded SeriesGraph heatmap, individual `1..10` ratings on aired episodes (`RN-044`), and real-time Bayesian community episode scores ($C = 5$, `RN-045`).
- **Advanced User Profiles, Favorites Showcase & Taste Compatibility (`ADR-013`):** On-read analytics (total watch time in days/hours, 5-status proportional bar & completion rate, `1..10` score histogram, Top Genres, Top Studios, Format & Release Decade breakdowns), orderable showcase of up to 5 favorite anime (`RN-046`), direct friendship actions, deterministic `%` taste compatibility (`RN-047`), and recent tracker activity strictly respecting `RN-024..025` and silent `404` blocks (`RN-031`).

---

### Architecture & Methodology

#### Spec-Driven Development (SDD)
This project follows a strict **Spec-Driven Development** workflow:
1. **Level 1 — Functional Spec (The WHAT):** [requirements.md](./specs/requirements.md) (`v2.1-final`, 47 business rules `RN-001..047`, V2.0/V2.1 features `F-IMP-001..002`, `F-BOT-001..007`, `F-TRK-008..009`, `F-PRF-001..003`, `Given / When / Then` acceptance criteria).
2. **Level 2 — Architecture & Contracts (The HOW):**
   - [architect.md](./specs/architect.md) (`v2.1-final`) — Hexagonal architecture, stack (Java 21, Spring Boot 3.4+, PostgreSQL 16+ 3NF, Caffeine, Resilience4j, OIDC + M2M), ports, and multi-client flows.
   - [openapi.yaml](./specs/openapi.yaml) — OpenAPI 3.1 API-First contract (`/api/v1`, `v1.4.0`) with RFC 9457 error handling.
   - [ADR-001 to ADR-013](./specs/adr/) — Architectural Decision Records.
   - [tasks.md](./specs/tasks.md), [tasks/phase-5.md](./specs/tasks/phase-5.md) & [tasks/phase-6.md](./specs/tasks/phase-6.md) — Atomic TDD task breakdowns (`T-001..T-046`).
3. **Level 3 — Implementation & Quality Gates:**
   - **Backend (`./backend`):** Java 21 / Spring Boot 3.4 — 273 automated tests (JUnit 5, Testcontainers PostgreSQL 16, WireMock, `ArchUnit` hexagonal isolation, JaCoCo ≥90% domain/application & ≥80% global).
   - **Web App (`./frontend`):** React 19 / TypeScript / Vite 6 / Tailwind CSS v4 — 27 Vitest tests + production bundle verification.
   - **Official Discord Bot (`./discord-bot`):** Node.js 22 LTS / TypeScript strict ESM (`NodeNext`) / `discord.js` v14 — 69 Vitest unit & privacy tests.

#### Hexagonal Architecture & API-First
The **Java** business core is completely decoupled from delivery mechanisms and external providers:
- **Pure Domain Core:** Entities, policies, and invariants with zero framework dependencies (`com.amane.domain`).
- **Multi-client by design:** Both the React Web UI and the Official Discord Bot consume the exact same `/api/v1` REST contracts, Optimistic Locking (`version`), `Bucket4j` per-user quotas (`RN-034`), and silent-block privacy rules (`RN-024..025`, `RN-031`).

---

### Quick Start (Local Stack, Discord Bot & MAL Migration)

1. **Core Infrastructure (PostgreSQL 16 + Keycloak 26 OIDC):**
   ```bash
   docker compose up -d postgres keycloak
   ```
   Or launch the containerized Web + Backend + DB + IdP stack (uses `https://api.tenrai.org/v1` Jikan v4-compatible episode feed by default; add `--profile jikan-local` and `AMANE_JIKAN_BASE_URL=http://jikan-rest:8080/v4` or `http://localhost:8085/v4` to self-host `jikanme/jikan-rest` + Redis locally):
   ```bash
   docker compose --profile full up --build
   ```
2. **Official Discord Bot (`./discord-bot`):**
   - Copy `discord-bot/.env.example` to `discord-bot/.env` and set `DISCORD_BOT_TOKEN` and `DISCORD_APPLICATION_ID` (`OIDC_CLIENT_ID=amane-discord-bot` is pre-configured in `infra/keycloak/amane-realm.json`).
   - Register Slash commands and run locally (`cd discord-bot && npm ci && npm run register-commands && npm run dev`), or start via Docker Compose:
     ```bash
     DISCORD_BOT_TOKEN=... DISCORD_APPLICATION_ID=... docker compose --profile full --profile discord-bot up --build
     ```
   - In Amane Web (**Settings → Discord Integration**), generate a 10-minute code (`AMN-XXXXXX`) and run `/vincular codigo:AMN-XXXXXX` in Discord.
3. **MyAnimeList Import / Export:**
   - Open **My List** (or **Settings**) in Amane Web → **Import / Export List (MAL)**, choose `SKIP` or `OVERWRITE`, upload your `.xml`, `.xml.gz`, or `.json` file to view the `MalImportReport`, or download your list anytime as `XML (MAL)` or `JSON`.

---

### Out of Scope (V2.0)
- **NOT** a streaming platform (no video hosting or playback).
- **NOT** an open social network (no public forums or walls; interactions are peer-to-peer between friends).
- **NOT** a human-written news portal (updates are derived automatically from external catalog metadata).
- **NOT** a Manga or Light Novel tracker yet (Anime only; planned in future backlog).

---

### Roadmap

```mermaid
flowchart LR
    F0["Phase 0: Functional Spec (SDD I)"] --> F1["Phase 1: Architecture (SDD II)"]
    F1 --> F2["Phase 2: Core Backend (Java / Spring Boot)"]
    F2 --> F3["Phase 3: Tracker & Social V1.0"]
    F3 --> F4["Phase 4: Discovery, News & Metrics"]
    F4 --> F5["Phase 5: Ecosystem V2.0 (Discord Bot, MAL Import)"]
    F5 --> F6["Phase 6: Experience V2.1 (Profile Analytics & IMDb Episodes)"]
```

- **[x] Phase 0 — Formal Specification (SDD I):** `requirements.md` with 47 business rules and zero TBDs.
- **[x] Phase 1 — Architecture & Contracts (SDD II):** `architect.md`, `openapi.yaml` (OpenAPI 3.1 `v1.4.0`), `ADR-001..013`, and `tasks.md`.
- **[x] Phase 2 — Core Backend (Java 21 / Spring Boot):** Pure domain, PostgreSQL 3NF schema (`V001..V004`), AniList & Jikan v4 adapters with resilience, OIDC security, and 273 automated tests passing with JaCoCo gates.
- **[x] Phase 3 — Tracker & Social UI V1.0:** React 19 + TypeScript minimalist web interface, live L2-first autocomplete, genre filtering across catalog and lists, dedicated user profiles, inline episode progress input, recommendation inbox, and notifications.
- **[x] Phase 4 — Discovery & Community Metrics:** Bilingual ES/EN affinity explanations, idempotent sequel detection (`V002`), Micrometer metrics, and Bayesian Amane Community Top (`ADR-009`).
- **[x] Phase 5 — Ecosystem V2.0:** Official multi-client Discord Bot (9 Slash commands `/ayuda`, `/vincular`, `/viendo`, `/perfil`, `/anime`, `/recomendar`, `/buzon`, `/descubrir`, `/novedades` with Rich Embeds, OAuth2 M2M & ephemeral privacy, `ADR-010`) and bidirectional MyAnimeList `.xml` / `.xml.gz` / `.json` import & export (`ADR-011`).
- **[x] Phase 6 — Experience V2.1:** Hybrid episode catalog & IMDb/SeriesGraph per-episode heatmap and `1..10` Bayesian ratings (`ADR-012`), plus advanced profile analytics, orderable Top 5 Favorites showcase, and friend taste compatibility (`ADR-013`).

---

<a id="español"></a>
## Español

> **Un tracker de anime minimalista y multi-cliente centrado en el descubrimiento, recomendaciones entre amigos, alertas automáticas de secuelas e interoperabilidad completa con MyAnimeList.**

### Acerca de Amane

**Amane** nace de la inspiración en herramientas ligeras y directas como *Trackma*, pero dando un paso adelante en una de las mayores necesidades de la comunidad: **el descubrimiento de contenido y el intercambio cercano de recomendaciones tanto en Web como en Discord**.

#### ¿Qué problema resuelve?
- **Sobrecarga visual y cognitiva:** Las plataformas masivas tradicionales (MyAnimeList, AniList) están sobrecargadas de foros, muros públicos y elementos que entorpecen la tarea primordial: *actualizar rápido lo que estás viendo y saber qué ver a continuación*.
- **Recomendaciones perdidas en el chat:** Cuando un amigo te recomienda un anime en WhatsApp o Discord, el mensaje suele quedar en el olvido. Amane introduce un buzón formal y accionable en tu perfil (e integración directa con `/recomendar` desde Discord) para recibir sugerencias de tus amigos y enviarlas a tu lista de pendientes con un solo clic.

---

### Pilares y Funcionalidades Principales

#### 1. Tracker Minimalista y Ágil
- Control de estados canónicos: `PLANNING`, `WATCHING`, `COMPLETED`, `ON_HOLD` y `DROPPED`.
- Actualización rápida de progreso de episodios (`+1`, `-1`, input numérico directo), con soporte para animes en emisión abierta y los 5 formatos canónicos (`TV`, `MOVIE`, `OVA`, `ONA`, `SPECIAL`).
- Autocompletado predictivo en vivo (L2-First), filtrado por género en catálogo y listas, puntuación personal (escala 1 a 10) y privacidad configurable para lista y notas personales (`PUBLIC`, `FRIENDS_ONLY`, `PRIVATE`).

#### 2. Sistema de Rewatch y Métricas Bayesianas Comunitarias
- **Contador de revisualizaciones:** Registra cuántas veces volviste a ver tus animes favoritos (`vecesRevisto`).
- **Índice de Revisitado y Top Comunitario Amane:** Métricas regularizadas mediante *Bayesian Shrinkage* ($C = 15$ en revisitado y $C = 10$ en el Top Comunitario de Amane).

#### 3. Círculo Social y Buzón de Recomendaciones
- Amistades bilaterales consentidas con cuotas anti-spam, enfriamiento de 24 h ante rechazos y bloqueo silencioso (`404`).
- Envío de recomendaciones directas con nota personalizada explicativa (*"Tenés que ver esto por la animación"*).
- Aceptación en un clic: la obra se sincroniza con tu lista sin duplicados.

#### 4. Motor de Descubrimiento por Afinidad
- Sugerencias automáticas ponderadas según tus mejores calificaciones por géneros (60%), estudios de animación (25%) y puntuación comunitaria/global (15%).
- **Explicabilidad bilingüe (`ES`/`EN`) en lenguaje natural:** Cada sugerencia detalla en forma clara y conversacional el por qué se te recomienda.

#### 5. Feed Inteligente e Idempotente de Novedades y Secuelas
- Alertas automáticas idempotentes (etapas `ANNOUNCED` y `AIRING`) cuando se anuncian o estrenan nuevas temporadas, películas, OVAs o spin-offs de las franquicias que seguís.
- Tendencias globales y destacados de la temporada actual (calendario JST).

#### 6. Ecosistema V2.0: Bot Oficial de Discord y Migración MyAnimeList
- **Bot Oficial Multi-Cliente de Discord (`./discord-bot`):** 9 comandos Slash localizados (`ES`/`en-US`) con *Rich Embeds* — `/ayuda` (`/help`), `/vincular`, `/viendo` (listado + avance `+1` con autocompletado), `/perfil` (`/profile` con analíticas V2.1, Vitrina de 5 Favoritos y `%` de compatibilidad con amigos), `/anime` (ficha visual pública `GUEST` con portada, scores Bayesiano/Global, índice de revisitado y mejor episodio IMDb), `/recomendar`, `/buzon` (`/inbox` para aceptar/descartar), `/descubrir` (`/discover` por afinidad) y `/novedades` — autenticando mediante OAuth2 M2M (`client_credentials`, `ROLE_DISCORD_BOT`) + códigos efímeros SHA-256 de un solo uso (`AMN-XXXXXX`, TTL de 10 min) y respuestas efímeras (`ephemeral: true`) por defecto en canales compartidos (`ADR-010`).
- **Importación y Exportación Bidireccional MyAnimeList (`ADR-011`):** Importación de listas `.xml`, `.xml.gz` (streaming con protección anti-XXE y anti-gzip-bomb) y `.json` portable con resolución L2-First, consulta por lotes GraphQL `idMal_in` a AniList (≤50 IDs/request respetando las 25 req/min), fallback `UNLINKED` sin pérdida de obras, políticas `SKIP`/`OVERWRITE`, reporte detallado de adaptaciones `RN-004`/`RN-040` (`MalImportReport`) y exportación `mal-xml` / `mal-json`.

#### 7. Experiencia V2.1: Puntuación de Episodios estilo IMDb y Perfil Analítico Avanzado
- **Catálogo Híbrido de Episodios y Mapa de Calor estilo IMDb / SeriesGraph (`ADR-012`):** Hidratación por demanda vía Jikan REST v4 (`malId`) con `Bucket4j` + `Resilience4j` y fallback local determinístico (`V004`), mostrando títulos oficiales, fechas de emisión, badges `Filler` / `Recap`, mapa de calor cromático interactivo, calificación individual `1..10` en capítulos emitidos (`RN-044`) y media comunitaria bayesiana en tiempo real ($C = 5$, `RN-045`).
- **Perfil Avanzado, Vitrina de Favoritos y Compatibilidad de Gustos (`ADR-013`):** Analíticas *on-read* (tiempo total visto en días/horas, distribución proporcional de los 5 estados y tasa de finalización, histograma de notas `1..10`, Top Géneros, Top Estudios, formatos y décadas), vitrina ordenable de hasta 5 animes favoritos (`RN-046`), acciones directas de amistad, porcentaje determinístico de compatibilidad de gustos (`RN-047`) y actividad reciente respetando `RN-024..025` y bloqueos silenciosos `404` (`RN-031`).

---

### Arquitectura y Metodología

#### Spec-Driven Development (SDD)
Este proyecto sigue una metodología estricta de **desarrollo guiado por especificaciones**:
1. **Nivel 1 — Especificación Funcional (El QUÉ):** [requirements.md](./specs/requirements.md) (`v2.1-final`, 47 reglas de negocio `RN-001..047`, capacidades V2.0/V2.1 `F-IMP-001..002`, `F-BOT-001..007`, `F-TRK-008..009`, `F-PRF-001..003`, y criterios `Given / When / Then`).
2. **Nivel 2 — Arquitectura y Contratos (El CÓMO):**
   - [architect.md](./specs/architect.md) (`v2.1-final`) — Arquitectura hexagonal, stack (Java 21, Spring Boot 3.4+, PostgreSQL 16+ en 3FN, Caffeine, Resilience4j, OIDC + M2M), puertos y flujos multi-cliente.
   - [openapi.yaml](./specs/openapi.yaml) — Contrato API-First OpenAPI 3.1 (`/api/v1`, `v1.4.0`) con manejo de errores RFC 9457.
   - [ADR-001 a ADR-013](./specs/adr/) — Architectural Decision Records.
   - [tasks.md](./specs/tasks.md), [tasks/phase-5.md](./specs/tasks/phase-5.md) y [tasks/phase-6.md](./specs/tasks/phase-6.md) — Desgloses atómicos TDD (`T-001..T-046`).
3. **Nivel 3 — Implementación y Gates de Calidad:**
   - **Backend (`./backend`):** Java 21 / Spring Boot 3.4 — 273 tests automatizados (JUnit 5, Testcontainers PostgreSQL 16, WireMock, aislamiento hexagonal con `ArchUnit` y cobertura JaCoCo ≥90% dominio/aplicación y ≥80% global).
   - **Web App (`./frontend`):** React 19 / TypeScript / Vite 6 / Tailwind CSS v4 — 27 tests en Vitest + build productivo verificado.
   - **Bot Oficial de Discord (`./discord-bot`):** Node.js 22 LTS / TypeScript ESM estricto (`NodeNext`) / `discord.js` v14 — 69 tests unitarios y de privacidad en Vitest.

#### Arquitectura Hexagonal & Enfoque API-First
El núcleo del sistema en **Java** está completamente desacoplado de las interfaces de entrega y proveedores externos:
- **Core de Negocio Puro:** Entidades, políticas e invariantes sin dependencias de framework (`com.amane.domain`).
- **Múltiples Clientes soportados por diseño:** Tanto la interfaz Web React como el Bot Oficial de Discord consumen exactamente los mismos contratos `/api/v1`, control de concurrencia Optimistic Locking (`version`), cuotas `Bucket4j` por usuario (`RN-034`) y reglas de privacidad/bloqueos silenciosos (`RN-024..025`, `RN-031`).

---

### Puesta en Marcha Rápida (Stack Local, Bot de Discord y Migración MAL)

1. **Infraestructura Base (PostgreSQL 16 + Keycloak 26 OIDC):**
   ```bash
   docker compose up -d postgres keycloak
   ```
   O para levantar el stack completo contenedorizado (Web + Backend + Base de Datos + IdP; usa `https://api.tenrai.org/v1` compatible Jikan v4 por defecto para episodios, o sumá `--profile jikan-local` con `AMANE_JIKAN_BASE_URL=http://jikan-rest:8080/v4` / `http://localhost:8085/v4` para autoalojar `jikanme/jikan-rest` + Redis):
   ```bash
   docker compose --profile full up --build
   ```
2. **Bot Oficial de Discord (`./discord-bot`):**
   - Copiar `discord-bot/.env.example` a `discord-bot/.env` y configurar `DISCORD_BOT_TOKEN` y `DISCORD_APPLICATION_ID` (el cliente confidencial `OIDC_CLIENT_ID=amane-discord-bot` ya viene preconfigurado en `infra/keycloak/amane-realm.json`).
   - Registrar comandos Slash e iniciar en desarrollo (`cd discord-bot && npm ci && npm run register-commands && npm run dev`), o levantarlo junto con Docker Compose:
     ```bash
     DISCORD_BOT_TOKEN=... DISCORD_APPLICATION_ID=... docker compose --profile full --profile discord-bot up --build
     ```
   - En Amane Web (**Ajustes → Integración con Discord**), generar un código efímero de 10 minutos (`AMN-XXXXXX`) y ejecutar `/vincular codigo:AMN-XXXXXX` en Discord.
3. **Importación / Exportación MyAnimeList:**
   - Desde **Mi Lista** (o **Ajustes**) en Amane Web → **Importar / Exportar Lista (MAL)**, elegir la política `SKIP` u `OVERWRITE`, subir el archivo `.xml`, `.xml.gz` o `.json` para inspeccionar el `MalImportReport`, o descargar la lista en cualquier momento en formato `XML (MAL)` o `JSON`.

---

### Fuera de Alcance (V2.0)
- **NO** es una plataforma de streaming (no aloja ni reproduce archivos de video).
- **NO** es una red social abierta (sin foros públicos ni muros abiertos; las interacciones son *peer-to-peer* entre amigos).
- **NO** es un portal de noticias redactadas manualmente (las novedades se generan automáticamente mediante APIs externas).
- **NO** incluye aún gestión de Manga o Novelas Ligeras (solo Anime; previsto en el backlog posterior).

---

### Hoja de Ruta (Roadmap)

```mermaid
flowchart LR
    F0["Fase 0: Especificación (SDD I)"] --> F1["Fase 1: Arquitectura (SDD II)"]
    F1 --> F2["Fase 2: Core Backend (Java / Spring Boot)"]
    F2 --> F3["Fase 3: Tracker y Capa Social V1.0"]
    F3 --> F4["Fase 4: Descubrimiento y Métricas"]
    F4 --> F5["Fase 5: Ecosistema V2.0 (Bot Discord, Import MAL)"]
    F5 --> F6["Fase 6: Experiencia V2.1 (Perfil Analítico & Episodios IMDb)"]
```

- **[x] Fase 0 — Especificación Formal (SDD I):** `requirements.md` con 47 reglas de negocio y cero TBDs.
- **[x] Fase 1 — Diseño de Arquitectura y Contratos (SDD II):** `architect.md`, `openapi.yaml` (OpenAPI 3.1 `v1.4.0`), `ADR-001..013` y `tasks.md`.
- **[x] Fase 2 — Implementación del Core Backend (Java 21 / Spring Boot):** Dominio puro, esquema PostgreSQL 3FN (`V001..V004`), adaptadores AniList y Jikan v4 resilientes, seguridad OIDC y 273 tests automatizados con cobertura JaCoCo verificada.
- **[x] Fase 3 — Interfaz de Usuario V1.0:** Web minimalista en React 19 + TypeScript, autocompletado en vivo L2-first, filtros por género en catálogo y listas, perfiles dedicados, edición numérica directa de episodios, buzón social y notificaciones.
- **[x] Fase 4 — Descubrimiento y Métricas Comunitarias:** Explicabilidad bilingüe ES/EN, detección idempotente de secuelas (`V002`), métricas Micrometer y Top Comunitario Bayesiano de Amane (`ADR-009`).
- **[x] Fase 5 — Ecosistema V2.0:** Bot oficial multi-cliente de Discord (9 comandos Slash `/ayuda`, `/vincular`, `/viendo`, `/perfil`, `/anime`, `/recomendar`, `/buzon`, `/descubrir`, `/novedades` con Rich Embeds, OAuth2 M2M y privacidad efímera, `ADR-010`) e importación/exportación bidireccional MyAnimeList `.xml` / `.xml.gz` / `.json` (`ADR-011`).
- **[x] Fase 6 — Experiencia V2.1:** Catálogo híbrido de episodios + mapa de calor estilo IMDb/SeriesGraph y calificaciones bayesianas `1..10` (`ADR-012`), junto con perfil analítico avanzado, vitrina ordenable de 5 favoritos y compatibilidad de gustos entre amigos (`ADR-013`).

---

## License / Licencia

MIT — [LICENSE](./LICENSE)
