# Amane

<p align="center">
  <strong><a href="#english">English</a></strong> &nbsp;·&nbsp; <strong><a href="#español">Español</a></strong>
</p>

<p align="center">
  <a href="./specs/requirements.md"><img src="https://img.shields.io/badge/Methodology-Spec--Driven%20Development%20(SDD)-8A2BE2" alt="SDD"></a>
  <a href="./specs/architect.md"><img src="https://img.shields.io/badge/Status-V1.0%20%2B%20Phase%204%20Complete%20%7C%20Next%3A%20Phase%205-brightgreen" alt="Status"></a>
  <a href="https://www.java.com"><img src="https://img.shields.io/badge/Backend-Java%2021%20%2F%20Spring%20Boot%203.4-orange" alt="Java 21 / Spring Boot 3.4"></a>
  <a href="./frontend/package.json"><img src="https://img.shields.io/badge/Frontend-React%2019%20%2F%20TypeScript%20%2F%20Vite-61DAFB" alt="React 19 / TypeScript"></a>
  <a href="./specs/openapi.yaml"><img src="https://img.shields.io/badge/Architecture-Hexagonal%20%2F%20API--First-success" alt="Hexagonal / API-First"></a>
</p>

---

<a id="english"></a>
## English

> **A minimalist anime tracker focused on discovery, direct friend-to-friend recommendations, and automated sequel alerts.**

### About Amane

**Amane** draws inspiration from lightweight, direct tools like *Trackma*, while solving one of the biggest gaps in the community: **content discovery and close-circle recommendations**.

#### What problem does it solve?
- **Visual and cognitive overload:** Traditional massive platforms (MyAnimeList, AniList) are packed with public forums, feeds, and social noise that get in the way of the primary goal: *quickly updating what you are watching and knowing what to watch next*.
- **Recommendations lost in chat:** When a friend recommends an anime on WhatsApp or Discord, the message gets buried in chat history. Amane introduces a dedicated, actionable inbox in your profile to receive friend suggestions and move them to your `Plan to Watch` list in one click.

---

### Core Pillars & Features

#### 1. Minimalist & Fast Tracker
- Canonical watch statuses: `PLANNING`, `WATCHING`, `COMPLETED`, `ON_HOLD`, and `DROPPED`.
- Instant episode progress updates (`+1`, `-1`, manual edit) with full support for open-ended airing anime and all 5 canonical formats (`TV`, `MOVIE`, `OVA`, `ONA`, `SPECIAL`).
- Personal rating (1–10 scale) and configurable privacy for lists and personal notes (`PUBLIC`, `FRIENDS_ONLY`, `PRIVATE`).

#### 2. Rewatch System & Community Rewatchability Index
- **Rewatch counter:** Tracks how many times you have rewatched your favorite series (`rewatchCount`).
- **Community Rewatchability Index:** Percentage metric calculated via *Bayesian Shrinkage* ($C = 15$) measuring how likely a completed series is to be rewatched by the community.

#### 3. Social Circle & Recommendation Inbox
- Consensual bilateral friendships with anti-spam quotas, 24h rejection cooldown, and silent user blocking.
- Direct friend recommendations with a personal note (*"You have to watch this for the animation"*).
- One-click acceptance directly into your personal list without duplicates.

#### 4. Explainable Affinity Discovery Engine
- Automatic suggestions weighted by your highest-rated genres (60%), animation studios (25%), and global catalog rating (15%).
- **Natural-language explainability:** Every suggestion explains *why* it is recommended without cryptic numbers.

#### 5. Smart News & Sequel Feed
- Automatic alerts when new seasons, movies, OVAs, or spin-offs of franchises you follow are announced or start airing.
- Global trending titles and current seasonal highlights (JST calendar).

---

### Architecture & Methodology

#### Spec-Driven Development (SDD)
This project follows a strict **Spec-Driven Development** workflow:
1. **Level 1 — Functional Spec (The WHAT):** [requirements.md](./specs/requirements.md) (`v1.0-final`, 43 business rules `RN-001..043`, `Given / When / Then` acceptance criteria).
2. **Level 2 — Architecture & Contracts (The HOW):**
   - [architect.md](./specs/architect.md) — Hexagonal architecture, stack (Java 21, Spring Boot 3.4+, PostgreSQL 16+ 3NF, Caffeine, Resilience4j, OIDC), ports, and critical flows.
   - [openapi.yaml](./specs/openapi.yaml) — OpenAPI 3.1 API-First contract (`/api/v1`, `v1.2.0`) with RFC 9457 error handling.
   - [ADR-001 to ADR-009](./specs/adr/) — Architectural Decision Records.
   - [tasks.md](./specs/tasks.md) — Atomic TDD task breakdown for Core Backend implementation.
3. **Level 3 — Implementation:** Java 21 / Spring Boot 3.4 backend (`./backend`) + React 19 / TypeScript / Tailwind CSS v4 web app (`./frontend`), verified against `Given / When / Then`, `ArchUnit`, Vitest, and JaCoCo coverage gates (≥90% domain/application, ≥80% global).

#### Hexagonal Architecture & API-First
The **Java** business core is completely decoupled from delivery mechanisms and external providers:
- **Pure Domain Core:** Entities, policies, and invariants with zero framework dependencies.
- **Multi-client by design:**
  - Web UI (V1.0).
  - **Official Discord Bot (V2.0):** Commands (`/recomendar`, `/viendo`, `/novedades`) consuming the exact same API and ports.

---

### Out of Scope (V1.0)
- **NOT** a streaming platform (no video hosting or playback).
- **NOT** an open social network (no public forums or walls; interactions are peer-to-peer between friends).
- **NOT** a human-written news portal (updates are derived automatically from external catalog metadata).
- **NOT** a Manga or Light Novel tracker in V1.0 (Anime only).

---

### Roadmap

```mermaid
flowchart LR
    F0["Phase 0: Functional Spec (SDD I)"] --> F1["Phase 1: Architecture (SDD II)"]
    F1 --> F2["Phase 2: Core Backend (Java / Spring Boot)"]
    F2 --> F3["Phase 3: Tracker & Social V1.0"]
    F3 --> F4["Phase 4: Discovery, News & Metrics"]
    F4 --> F5["Phase 5: Ecosystem V2.0 (Discord Bot, MAL Import)"]
```

- **[x] Phase 0 — Formal Specification (SDD I):** `requirements.md` v1.0-final with 43 business rules and zero TBDs.
- **[x] Phase 1 — Architecture & Contracts (SDD II):** `architect.md`, `openapi.yaml` (OpenAPI 3.1), `ADR-001..008`, and `tasks.md`.
- **[x] Phase 2 — Core Backend (Java 21 / Spring Boot):** Pure domain, PostgreSQL 3NF schema, AniList adapter with resilience, OIDC security, and 130 automated tests passing with JaCoCo gates.
- **[x] Phase 3 — Tracker & Social UI V1.0:** React 19 + TypeScript minimalist web interface, live L2-first autocomplete, genre filtering across catalog and lists, dedicated user profiles, inline episode progress input, recommendation inbox, notifications, and interactive mockup mode.
- **[x] Phase 4 — Discovery & Community Metrics:** Bilingual ES/EN affinity explanations, idempotent sequel detection (`V002`), Micrometer metrics, and Bayesian Amane Community Top (`ADR-009`).
- **[ ] Phase 5 — Ecosystem V2.0:** Official Discord Bot and MAL XML/JSON list import/export.

---

<a id="español"></a>
## Español

> **Un tracker de anime minimalista y centrado en el descubrimiento, recomendaciones entre amigos y seguimiento de novedades.**

### Acerca de Amane

**Amane** nace de la inspiración en herramientas ligeras y directas como *Trackma*, pero dando un paso adelante en una de las mayores necesidades de la comunidad: **el descubrimiento de contenido y el intercambio cercano de recomendaciones**.

#### ¿Qué problema resuelve?
- **Sobrecarga visual y cognitiva:** Las plataformas masivas tradicionales (MyAnimeList, AniList) están sobrecargadas de foros, muros públicos y elementos que entorpecen la tarea primordial: *actualizar rápido lo que estás viendo y saber qué ver a continuación*.
- **Recomendaciones perdidas en el chat:** Cuando un amigo te recomienda un anime en WhatsApp o Discord, el mensaje suele quedar en el olvido. Amane introduce un buzón formal y accionable en tu perfil para recibir sugerencias de tus amigos y enviarlas a tu lista de pendientes con un solo clic.

---

### Pilares y Funcionalidades Principales

#### 1. Tracker Minimalista y Ágil
- Control de estados canónicos: `PLANNING`, `WATCHING`, `COMPLETED`, `ON_HOLD` y `DROPPED`.
- Actualización rápida de progreso de episodios (`+1`, `-1`, edición manual), con soporte para animes en emisión abierta y los 5 formatos canónicos (`TV`, `MOVIE`, `OVA`, `ONA`, `SPECIAL`).
- Puntuación personal (escala 1 a 10) y privacidad configurable para lista y notas personales (`PUBLIC`, `FRIENDS_ONLY`, `PRIVATE`).

#### 2. Sistema de Rewatch e Índice de Revisitado (Rewatchability)
- **Contador de revisualizaciones:** Registra cuántas veces volviste a ver tus animes favoritos (`vecesRevisto`).
- **Índice de Revisitado Comunitario:** Métrica porcentual regularizada mediante *Bayesian Shrinkage* ($C = 15$) que mide qué tan atractiva es una obra para ser vista nuevamente por la comunidad.

#### 3. Círculo Social y Buzón de Recomendaciones
- Amistades bilaterales consentidas con cuotas anti-spam, enfriamiento de 24 h ante rechazos y bloqueo silencioso.
- Envío de recomendaciones directas con nota personalizada explicativa (*"Tenés que ver esto por la animación"*).
- Aceptación en un clic: la obra se sincroniza con tu lista sin duplicados.

#### 4. Motor de Descubrimiento por Afinidad
- Sugerencias automáticas ponderadas según tus mejores calificaciones por géneros (60%), estudios de animación (25%) y calidad global del catálogo (15%).
- **Explicabilidad en lenguaje natural:** Cada sugerencia detalla en forma clara y conversacional el por qué se te recomienda.

#### 5. Feed Inteligente de Novedades y Secuelas
- Alertas automáticas cuando se anuncian o estrenan nuevas temporadas, películas, OVAs o spin-offs de las franquicias que seguís.
- Tendencias globales y destacados de la temporada actual (calendario JST).

---

### Arquitectura y Metodología

#### Spec-Driven Development (SDD)
Este proyecto sigue una metodología estricta de **desarrollo guiado por especificaciones**:
1. **Nivel 1 — Especificación Funcional (El QUÉ):** [requirements.md](./specs/requirements.md) (`v1.0-final`, 43 reglas de negocio `RN-001..043` y criterios de aceptación `Given / When / Then`).
2. **Nivel 2 — Arquitectura y Contratos (El CÓMO):**
   - [architect.md](./specs/architect.md) — Arquitectura hexagonal, stack (Java 21, Spring Boot 3.4+, PostgreSQL 16+ en 3FN, Caffeine, Resilience4j, OIDC), puertos y flujos críticos.
   - [openapi.yaml](./specs/openapi.yaml) — Contrato API-First OpenAPI 3.1 (`/api/v1`, `v1.2.0`) con manejo de errores RFC 9457.
   - [ADR-001 a ADR-009](./specs/adr/) — Architectural Decision Records.
   - [tasks.md](./specs/tasks.md) — Desglose atómico TDD para implementar el Core Backend.
3. **Nivel 3 — Implementación:** Backend en Java 21 / Spring Boot 3.4 (`./backend`) + Web App en React 19 / TypeScript / Tailwind CSS v4 (`./frontend`), verificados contra `Given / When / Then`, `ArchUnit`, Vitest y umbrales JaCoCo (≥90% dominio/aplicación, ≥80% global).

#### Arquitectura Hexagonal & Enfoque API-First
El núcleo del sistema en **Java** está completamente desacoplado de las interfaces de entrega y proveedores externos:
- **Core de Negocio Puro:** Entidades, políticas e invariantes sin dependencias de framework.
- **Múltiples Clientes soportados por diseño:**
  - Cliente Web (V1.0).
  - **Bot Oficial de Discord (V2.0):** Comandos (`/recomendar`, `/viendo`, `/novedades`) consumiendo exactamente la misma API y los mismos puertos.

---

### Fuera de Alcance (V1.0)
- **NO** es una plataforma de streaming (no aloja ni reproduce archivos de video).
- **NO** es una red social abierta (sin foros públicos ni muros abiertos; las interacciones son *peer-to-peer* entre amigos).
- **NO** es un portal de noticias redactadas manualmente (las novedades se generan automáticamente mediante APIs externas).
- **NO** incluye gestión de Manga o Novelas Ligeras en la V1.0 (solo Anime).

---

### Hoja de Ruta (Roadmap)

```mermaid
flowchart LR
    F0["Fase 0: Especificación (SDD I)"] --> F1["Fase 1: Arquitectura (SDD II)"]
    F1 --> F2["Fase 2: Core Backend (Java / Spring Boot)"]
    F2 --> F3["Fase 3: Tracker y Capa Social V1.0"]
    F3 --> F4["Fase 4: Descubrimiento y Métricas"]
    F4 --> F5["Fase 5: Ecosistema V2.0 (Bot Discord, Import MAL)"]
```

- **[x] Fase 0 — Especificación Formal (SDD I):** `requirements.md` v1.0-final con 43 reglas de negocio y cero TBDs.
- **[x] Fase 1 — Diseño de Arquitectura y Contratos (SDD II):** `architect.md`, `openapi.yaml` (OpenAPI 3.1), `ADR-001..008` y `tasks.md`.
- **[x] Fase 2 — Implementación del Core Backend (Java 21 / Spring Boot):** Dominio puro, esquema PostgreSQL 3FN, adaptador AniList resiliente, seguridad OIDC y 130 tests automatizados con cobertura JaCoCo verificada.
- **[x] Fase 3 — Interfaz de Usuario V1.0:** Web minimalista en React 19 + TypeScript, autocompletado en vivo L2-first, filtros por género en catálogo y listas, perfiles dedicados, edición numérica directa de episodios, buzón social, notificaciones y modo mockup interactivo.
- **[x] Fase 4 — Descubrimiento y Métricas Comunitarias:** Explicabilidad bilingüe ES/EN, detección idempotente de secuelas (`V002`), métricas Micrometer y Top Comunitario Bayesiano de Amane (`ADR-009`).
- **[ ] Fase 5 — Ecosistema V2.0:** Bot oficial de Discord e importación/exportación MAL (XML/JSON).

---

## License / Licencia

MIT — [LICENSE](./LICENSE)
