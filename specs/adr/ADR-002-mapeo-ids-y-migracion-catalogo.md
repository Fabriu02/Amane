# ADR-002: Mapeo de IDs externos, prevención de colisiones y estrategia de migración de catálogo

- **Estado:** Aceptado
- **Fecha:** 2026-12-23
- **Fase SDD:** Fase 1 — Arquitectura (SDD II)
- **Relacionado con:** [ADR-001](./ADR-001-fuente-externa-catalogo.md)
- **Requisitos trazables:** `F-TRK-001`, `F-AUTH-006`, `F-NOT-001`, `RN-001`, `RN-023`, Fase 5 (importación/exportación MAL)

---

## 1. Contexto

Al adoptar **AniList GraphQL API v2** como adaptador inicial detrás de `AnimeCatalogPort` (`ADR-001`) y contemplar la posibilidad de cambiar o combinar fuentes externas si el proyecto crece (ej. Jikan/MAL self-hosted, Kitsu o catálogo propio), Amane necesita una estrategia de identificación de obras que:
- Evite colisiones entre identificadores numéricos de distintos proveedores (ej. `anilistId = 21` vs. `malId = 21`).
- Garantice inmutabilidad de las referencias internas (`AnimeEntry.animeId`, `Recommendation.animeId`, `Anime.secuelas`, `Notificacion.enlaceAccion = /anime/{id}`).
- Permita importar listas de MyAnimeList (Fase 5) sin duplicar obras existentes.
- Preserve los datos históricos de los usuarios ante obras que no tengan equivalencia 1:1 en un proveedor alternativo.

---

## 2. Decisión

### 2.1 Identificador interno canónico (`UUIDv7`)
- Cada obra almacenada en Amane recibe un identificador interno inmutable **`anime.id` de tipo `UUIDv7`**, generado por el sistema en el momento de alta en el catálogo local.
- Todas las entidades del dominio, claves foráneas, rutas de API (`/api/v1/animes/{id}`) y enlaces de notificación referencian exclusivamente este `UUIDv7`.

### 2.2 Tabla dedicada de mapeo multi-proveedor (`anime_external_id`)
Los identificadores de fuentes externas se almacenan en una tabla separada:
- `id`: `UUIDv7` (clave primaria).
- `anime_id`: `UUIDv7` (FK a `anime.id`).
- `provider`: enum extensible (`ANILIST`, `MAL`, y a futuro `KITSU`, `ANIDB`, `TMDB`).
- `external_id`: `VARCHAR(64)` (string para soportar proveedores numéricos o alfanuméricos).
- `synced_at`: marca temporal UTC de última verificación/sincronización con ese proveedor.

**Restricciones de integridad:**
- `UNIQUE (provider, external_id)`: impide colisiones entre proveedores y evita duplicar una misma obra externa.
- Índice sobre `(anime_id, provider)` para consultas inversas y resolución rápida en exportación/sincronización.

### 2.3 Captura dual automática y resolución de identidad
1. Cada vez que `AniListCatalogAdapter` incorpora o actualiza una obra:
   - Busca primero por `(ANILIST, anilistId)`.
   - Si no existe, busca por `(MAL, idMal)` (cuando `idMal != null`) para evitar duplicados si la obra ya había ingresado previamente por una importación MAL.
   - Si no existe en ninguno, crea el registro en `anime` con un nuevo `UUIDv7` y registra `(ANILIST, anilistId)` y, si está presente, `(MAL, idMal)` en `anime_external_id`.
2. Si una obra ya existía sin `malId` y una sincronización posterior lo recibe desde AniList, se inserta la fila `(MAL, idMal)` asociada al mismo `anime_id`.

### 2.4 Estrategia de migración de proveedor y casos borde
- **Cambio de adaptador activo (ej. AniList → Jikan/MAL):** el nuevo adaptador resuelve las obras existentes usando sus filas `(MAL, external_id)` ya acumuladas en `anime_external_id`, sin alterar ningún `anime.id` ni datos de usuario.
- **Obras sin equivalencia automática (`UNLINKED`):**
  - Las obras sin `malId` (ej. ONAs recientes o especiales) se intentan reconciliar en migración mediante cruce controlado (título normalizado + año de emisión + formato canónico, o dataset puente como `anime-offline-database`).
  - Si no existe coincidencia confiable, la obra pasa a estado de catálogo `UNLINKED` (solo lectura local, sin sincronización externa automática) y **nunca se elimina** si posee registros `AnimeEntry` o `Recommendation` asociados.
- **Portabilidad de usuario (`F-AUTH-006`, `RN-023`):** la exportación JSON del usuario incluye `animeId` (UUID interno) junto con `externalIds` (`{ anilistId, malId }`) para garantizar portabilidad real fuera de Amane.

---

## 3. Alternativas evaluadas y descartadas

| Alternativa | Motivo de descarte |
| :--- | :--- |
| **Usar `anilistId` directamente como `Anime.id`** | Acopla el dominio, URLs y claves foráneas a AniList; provoca colisiones directas al migrar a MAL/Jikan y rompe la Arquitectura Hexagonal. |
| **Columnas fijas `anilist_id` y `mal_id` en tabla `anime`** | Más simple al inicio, pero obliga a modificar el esquema ante cada nuevo proveedor o ante discrepancias 1:N (splits/merges de OVAs/especiales entre catálogos). |

---

## 4. Consecuencias

### Positivas
- Independencia real del proveedor externo: cambiar `AnimeCatalogPort` no afecta al dominio ni a las listas de usuarios.
- Cero colisiones entre proveedores (`UNIQUE (provider, external_id)`).
- Importación MAL (Fase 5) preparada desde el diseño inicial sin duplicaciones.
- `UUIDv7` ofrece orden cronológico y mejor localidad en índices B-Tree que `UUIDv4`.

### Trade-offs asumidos
- Requiere un lookup indexado en `anime_external_id` al resolver obras desde adaptadores externos (costo mínimo con índice único).
- Exige un estado de catálogo `UNLINKED` para manejar con seguridad obras huérfanas tras un eventual cambio de proveedor.
