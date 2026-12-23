# ADR-005: Modelo de datos relacional en PostgreSQL 16+ (3FN estricta y extensible)

- **Estado:** Aceptado
- **Fecha:** 2026-12-23
- **Fase SDD:** Fase 1 — Arquitectura (SDD II)
- **Relacionado con:** [ADR-001](./ADR-001-fuente-externa-catalogo.md), [ADR-002](./ADR-002-mapeo-ids-y-migracion-catalogo.md), [ADR-003](./ADR-003-cache-sincronizacion-y-resiliencia.md), [ADR-004](./ADR-004-temporadas-tendencias-y-fechas.md)
- **Requisitos trazables:** `RN-001` a `RN-043`, `F-AUTH-001..006`, `F-TRK-001..007`, `F-SOC-001..006`, `F-REC-001`, `F-NOT-001`, `F-NTF-001..002`

---

## 1. Contexto

Amane requiere un modelo de datos relacional que:
- Cumpla estrictamente con la **Tercera Forma Normal (3FN)** como requisito mínimo (atributos atómicos, sin dependencias parciales ni transitivas).
- Garantice a nivel de base de datos las invariantes críticas de las 43 reglas de negocio (`RN-001..043`).
- Permita despliegue simple en una sola instancia (**PostgreSQL 16+** + **Flyway**) sin motores de búsqueda externos adicionales en V1.0.
- Sea flexible para incorporar evoluciones planificadas sin refactorizar tablas existentes: vinculación multi-proveedor por cuenta, nuevos idiomas de títulos, **Top Comunitario de Amane** (Fase 4), **grupos de amigos** (V1.1) y **Bot de Discord** (V2.0).

---

## 2. Decisión

### 2.1 Motor, migraciones y extensiones
- **Base de datos:** **PostgreSQL 16+**.
- **Migraciones:** **Flyway** con scripts SQL versionados (`V001__*.sql`), prohibiendo `ddl-auto=update` en producción.
- **Claves primarias:** `UUID` (`UUIDv7` generado por aplicación, ordenable por tiempo y agnóstico de proveedor según `ADR-002`).
- **Timestamps:** `TIMESTAMPTZ` en UTC (`ADR-004`).
- **Búsqueda difusa multi-idioma:** extensión **`pg_trgm`** con índice GIN sobre `anime_titles(title)` para búsqueda rápida en local/fallback (`ADR-003`).

### 2.2 Esquema lógico (3FN estricta)

#### Módulo Identidad y Privacidad (`RN-013..016`, `RN-020..025`)
1. **`users`**
   - `id UUID PK`, `username VARCHAR(20)` (nullable solo en `PENDING_ONBOARDING`; en `DELETED` toma identificador anónimo no reutilizable según `RN-022`), `email VARCHAR(255)` (nullable para anonimización `RN-022`), `account_status VARCHAR(24) NOT NULL` (`PENDING_ONBOARDING|ACTIVE|PENDING_DELETION|DELETED`), `bio VARCHAR(250)`, `list_visibility VARCHAR(16) NOT NULL DEFAULT 'PUBLIC'`, `notes_visibility VARCHAR(16) NOT NULL DEFAULT 'PRIVATE'`, `created_at TIMESTAMPTZ NOT NULL`, `last_login_at TIMESTAMPTZ`, `scheduled_deletion_at TIMESTAMPTZ`.
   - *Constraints:* `UNIQUE (LOWER(username)) WHERE username IS NOT NULL`.
2. **`user_identities`** *(desacoplada 1:N para soportar múltiples proveedores vinculados a futuro sin alterar `users`)*
   - `id UUID PK`, `user_id UUID NOT NULL FK -> users(id) ON DELETE CASCADE`, `auth_provider VARCHAR(32) NOT NULL`, `external_id VARCHAR(255) NOT NULL`, `linked_at TIMESTAMPTZ NOT NULL`.
   - *Constraints:* `UNIQUE (auth_provider, external_id)` (`RN-014`). En purga física (`RN-022`), se eliminan las filas de `user_identities` del usuario purgado.
3. **`notification_preferences`** *(1:1 con `users`, `RN-018`)*
   - `user_id UUID PK FK -> users(id) ON DELETE CASCADE`, `email_recommendations BOOLEAN NOT NULL DEFAULT FALSE`, `email_friend_requests BOOLEAN NOT NULL DEFAULT FALSE`, `email_sequels BOOLEAN NOT NULL DEFAULT FALSE`, `updated_at TIMESTAMPTZ NOT NULL`.
4. **`notifications`** (`RN-017`, `F-NTF-001`)
   - `id UUID PK`, `user_id UUID NOT NULL FK -> users(id) ON DELETE CASCADE`, `type VARCHAR(32) NOT NULL`, `title VARCHAR(80) NOT NULL`, `message VARCHAR(280) NOT NULL`, `action_url VARCHAR(255) NOT NULL`, `is_read BOOLEAN NOT NULL DEFAULT FALSE`, `created_at TIMESTAMPTZ NOT NULL`.
   - *Índices:* `(user_id, is_read, created_at DESC)`.

#### Módulo Catálogo de Anime (`ADR-001..004`, `RN-039..043`)
5. **`animes`** *(solo metadatos atómicos de catálogo en 3FN)*
   - `id UUID PK`, `canonical_title VARCHAR(255) NOT NULL`, `format VARCHAR(16) NOT NULL` (`TV|MOVIE|OVA|ONA|SPECIAL`), `total_episodes INT CHECK (total_episodes > 0)` (nullable para `RN-039`), `duration_minutes INT CHECK (duration_minutes > 0)`, `airing_status VARCHAR(20) NOT NULL` (`AIRING|FINISHED|NOT_YET_AIRED`), `season VARCHAR(10)`, `season_year SMALLINT`, `start_date DATE`, `cover_image_url VARCHAR(512)`, `global_score NUMERIC(4,2)`, `catalog_status VARCHAR(16) NOT NULL DEFAULT 'LINKED'` (`LINKED|UNLINKED`), `last_synced_at TIMESTAMPTZ NOT NULL`.
6. **`anime_external_ids`** (`ADR-002`)
   - `id UUID PK`, `anime_id UUID NOT NULL FK -> animes(id)`, `provider VARCHAR(24) NOT NULL`, `external_id VARCHAR(64) NOT NULL`, `synced_at TIMESTAMPTZ NOT NULL`.
   - *Constraints:* `UNIQUE (provider, external_id)`, índice `(anime_id, provider)`.
7. **`anime_titles`** *(1FN/3FN pura para búsqueda multi-idioma y extensible a nuevos idiomas)*
   - `id UUID PK`, `anime_id UUID NOT NULL FK -> animes(id) ON DELETE CASCADE`, `title VARCHAR(300) NOT NULL`, `title_type VARCHAR(16) NOT NULL` (`ROMAJI|ENGLISH|NATIVE|SYNONYM`), `language_code VARCHAR(8)`.
   - *Índices:* `GIN (title gin_trgm_ops)` + `UNIQUE (anime_id, title_type, title)`.
8. **`genres`** y **`anime_genres`** *(N:M normalizada para `RN-036` y `F-TRK-001`)*
   - `genres (id UUID PK, name VARCHAR(64) NOT NULL UNIQUE)`
   - `anime_genres (anime_id UUID FK -> animes(id) ON DELETE CASCADE, genre_id UUID FK -> genres(id), PRIMARY KEY (anime_id, genre_id))`
9. **`studios`** y **`anime_studios`** *(N:M normalizada para `RN-036`)*
   - `studios (id UUID PK, name VARCHAR(120) NOT NULL UNIQUE)`
   - `anime_studios (anime_id UUID FK -> animes(id) ON DELETE CASCADE, studio_id UUID FK -> studios(id), PRIMARY KEY (anime_id, studio_id))`
10. **`anime_relations`** (`F-NOT-001`, `RN-043`)
    - `source_anime_id UUID NOT NULL FK -> animes(id) ON DELETE CASCADE`, `target_anime_id UUID NOT NULL FK -> animes(id) ON DELETE CASCADE`, `relation_type VARCHAR(20) NOT NULL` (`SEQUEL|PREQUEL|SPIN_OFF|SIDE_STORY`).
    - *Constraints:* `PRIMARY KEY (source_anime_id, target_anime_id, relation_type)`, `CHECK (source_anime_id <> target_anime_id)`.
11. **`anime_metrics`** *(read-model 1:1 calculado por batch asíncrono — `RN-012` y futuro Top Amane de `ADR-004`)*
    - `anime_id UUID PK FK -> animes(id) ON DELETE CASCADE`, `completed_count INT NOT NULL DEFAULT 0`, `rewatched_count INT NOT NULL DEFAULT 0`, `rewatch_index NUMERIC(5,2)` (nullable si `completed_count = 0`), `amane_score NUMERIC(4,2)` (nullable, reservado Fase 4), `amane_score_count INT NOT NULL DEFAULT 0`, `calculated_at TIMESTAMPTZ NOT NULL`.

#### Módulo Tracker Personal (`RN-001..004`, `RN-011`, `RN-026..028`, `RN-035`, `RN-039..042`)
12. **`anime_entries`**
    - `id UUID PK`, `user_id UUID NOT NULL FK -> users(id) ON DELETE CASCADE`, `anime_id UUID NOT NULL FK -> animes(id)`, `status VARCHAR(16) NOT NULL` (`PLANNING|WATCHING|COMPLETED|ON_HOLD|DROPPED`), `episodes_watched INT NOT NULL DEFAULT 0 CHECK (episodes_watched >= 0)`, `rewatch_count INT NOT NULL DEFAULT 0 CHECK (rewatch_count >= 0)`, `rewatch_active BOOLEAN NOT NULL DEFAULT FALSE`, `score SMALLINT CHECK (score BETWEEN 1 AND 10)`, `notes VARCHAR(500)`, `version BIGINT NOT NULL DEFAULT 0` *(Optimistic Locking para concurrencia en `+1`)*, `created_at TIMESTAMPTZ NOT NULL`, `updated_at TIMESTAMPTZ NOT NULL`.
    - *Constraints:* `UNIQUE (user_id, anime_id)` (`RN-001`).
    - *Índices:* `(user_id, status, updated_at DESC)` para listas paginadas y `(user_id, score)` para motor de afinidad (`RN-036`, `RN-038`).

#### Módulo Social y Recomendaciones (`RN-005..009`, `RN-022`, `RN-029..033`)
13. **`friendships`**
    - `id UUID PK`, `requester_id UUID NOT NULL FK -> users(id)`, `addressee_id UUID NOT NULL FK -> users(id)`, `status VARCHAR(16) NOT NULL` (`PENDING|ACCEPTED|REJECTED|CANCELLED`), `created_at TIMESTAMPTZ NOT NULL`, `resolved_at TIMESTAMPTZ`.
    - *Constraints:* `CHECK (requester_id <> addressee_id)`; índice único simétrico parcial `UNIQUE (LEAST(requester_id, addressee_id), GREATEST(requester_id, addressee_id)) WHERE status IN ('PENDING', 'ACCEPTED')`.
    - *Índices:* `(requester_id, created_at DESC)` (cuota 25/24h `RN-032`) y `(requester_id, addressee_id, resolved_at DESC)` (enfriamiento 24h `RN-029`).
14. **`recommendations`**
    - `id UUID PK`, `sender_id UUID FK -> users(id) ON DELETE SET NULL` *(nullable para anonimización `RN-022`)*, `recipient_id UUID NOT NULL FK -> users(id) ON DELETE CASCADE`, `anime_id UUID NOT NULL FK -> animes(id)`, `reason VARCHAR(280) NOT NULL CHECK (char_length(reason) BETWEEN 10 AND 280)`, `status VARCHAR(16) NOT NULL` (`PENDING|ACCEPTED|DISMISSED`), `sent_at TIMESTAMPTZ NOT NULL`, `resolved_at TIMESTAMPTZ`.
    - *Constraints:* `CHECK (sender_id IS NULL OR sender_id <> recipient_id)` (`RN-006`); índice único parcial `UNIQUE (recipient_id, anime_id) WHERE status = 'PENDING'` (`RN-008`).
    - *Índices:* `(sender_id, sent_at DESC)` (cuota 60/24h `RN-033`) y `(sender_id, recipient_id) WHERE status = 'PENDING'` (tope 15 pendientes por amigo `RN-033`).
15. **`user_blocks`** (`RN-031`)
    - `id UUID PK`, `blocker_id UUID NOT NULL FK -> users(id) ON DELETE CASCADE`, `blocked_id UUID NOT NULL FK -> users(id) ON DELETE CASCADE`, `created_at TIMESTAMPTZ NOT NULL`.
    - *Constraints:* `UNIQUE (blocker_id, blocked_id)`, `CHECK (blocker_id <> blocked_id)`.

---

## 3. Verificación de 3FN y extensibilidad

- **1FN:** Cero columnas multivaluadas o arrays (`anime_titles`, `anime_genres`, `anime_studios`, `anime_relations` normalizadas).
- **2FN:** Todas las tablas con clave compuesta (`anime_genres`, `anime_studios`, `anime_relations`) carecen de atributos no clave dependientes parcialmente.
- **3FN:** Ningún atributo no clave depende transitivamente de otro atributo no clave; las métricas derivadas comunitarias viven aisladas en `anime_metrics` (read-model 1:1).
- **Extensibilidad verificada:**
  - Vinculación de múltiples proveedores OIDC por usuario → `user_identities` ya es 1:N.
  - Top Comunitario de Amane (Fase 4) → `anime_metrics` ya prevé `amane_score` y `amane_score_count`.
  - Grupos de amigos y recomendaciones colectivas (V1.1) → se agregan tablas `friend_groups` y `friend_group_members` referenciando `users(id)` sin alterar tablas existentes.
  - Bot de Discord (V2.0) → consume los mismos puertos y cuenta con `version` en `anime_entries` para concurrencia multi-cliente.
