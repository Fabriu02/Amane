# ADR-006: Estrategia de manejo de errores (principios de Page-Jones + RFC 9457)

- **Estado:** Aceptado
- **Fecha:** 2026-12-23
- **Fase SDD:** Fase 1 — Arquitectura (SDD II)
- **Relacionado con:** [ADR-003](./ADR-003-cache-sincronizacion-y-resiliencia.md)
- **Requisitos trazables:** `RN-001` a `RN-043`, `F-AUTH-001`, `F-TRK-001..007`, `F-SOC-001..006`

---

## 1. Contexto

Amane necesita una estrategia uniforme de manejo de errores que mantenga limpio el núcleo de negocio en Java / Spring Boot (Arquitectura Hexagonal), permita que cada capa reconozca y resuelva fallos únicamente cuando posee el contexto adecuado, y exponga respuestas predecibles tanto para la UI Web (V1.0) como para el futuro Bot de Discord (V2.0).

---

## 2. Decisión

Se adopta un enfoque de dos capas que combina los **principios de diseño orientado a objetos de Meilir Page-Jones** (baja conascencia, cohesión, *fail-fast* por contrato y polimorfismo) en el dominio con el estándar **RFC 9457 (`Problem Details for HTTP APIs`)** en el adaptador Web.

### 2.1 Reglas de diseño en el Dominio y Adaptadores (Page-Jones)
1. **Reconocer y resolver en el nivel correcto de abstracción:**
   - Un componente solo captura y resuelve un error localmente si posee el conocimiento contextual suficiente para recuperarse sin romper su contrato (ej. `AniListCatalogAdapter` aplica fallback a búsqueda local en PostgreSQL cuando AniList falla, según `ADR-003`).
   - Si el fallo viola una invariante o precondición de negocio, el objeto aplica **fail-fast** y propaga una excepción de dominio explícita para impedir corrupción de estado.
2. **Baja conascencia y frontera de puertos:**
   - Prohibido devolver códigos mágicos primitivos (`-1`, `"ERR_01"`) desde el dominio.
   - Ninguna excepción de infraestructura (`SQLException`, `DataIntegrityViolationException`, excepciones HTTP/GraphQL de AniList o SES) atraviesa un puerto hacia el dominio; los adaptadores de salida la traducen a excepciones de dominio o la encapsulan como fallo técnico controlado.
3. **Jerarquía polimórfica acotada (`RuntimeException` para compatibilidad con `@Transactional`):**
   - Clase base abstracta `AmaneDomainException` (con `errorCode` estable y mensaje semántico).
   - Familias de negocio cohesivas:
     - `ResourceNotFoundException` → HTTP `404` (incluye perfiles ocultos por bloqueo silencioso `RN-031`).
     - `ConflictException` → HTTP `409` (ej. duplicado en lista `RN-001`, recomendación `PENDING` duplicada `RN-008`, colisión de `username` `RN-016`, conflicto de concurrencia Optimistic Locking).
     - `DomainRuleViolationException` → HTTP `422` (ej. rewatch en obra en emisión `RN-040`, auto-recomendación `RN-006`, enfriamiento de 24h `RN-029`).
     - `AccessDeniedDomainException` → HTTP `403` (ej. lista `FRIENDS_ONLY`/`PRIVATE` `RN-024`, cuenta en `PENDING_ONBOARDING` o `PENDING_DELETION`).
     - `QuotaExceededException` → HTTP `429` (ej. 25 solicitudes/24h `RN-032`, 15 pendientes por amigo / 60 por día `RN-033`, rate limit técnico 15 req/min `RN-034`).

### 2.2 Contrato uniforme en el borde HTTP (`RFC 9457 ProblemDetail`)
Un único `@RestControllerAdvice` en el adaptador Web traduce toda excepción a `application/problem+json` (RFC 9457, soporte nativo de Spring Boot 3+):
- Campos estándar: `type`, `title`, `status`, `detail`, `instance`.
- Extensiones estables de Amane:
  - `errorCode`: identificador máquina-legible estable (ej. `ONBOARDING_REQUIRED`, `FRIENDSHIP_COOLDOWN_ACTIVE`, `REWATCH_NOT_ALLOWED`).
  - `timestamp`: instante UTC ISO-8601 (`ADR-004`).
  - `fieldErrors` *(solo en `400 Bad Request` de validación de entrada)*: mapa de campo → motivo.
  - Cabecera `Retry-After` obligatoria en respuestas `429` (`RN-034`).
- **Higiene de seguridad:** ante errores `500 Internal Server Error`, se registra el stack trace con `correlationId` en logs internos pero nunca se filtran detalles de SQL, clases internas ni trazas al cliente.

---

## 3. Alternativas evaluadas y descartadas

| Alternativa | Motivo de descarte |
| :--- | :--- |
| **Códigos de error planos / retornos primitivos** | Genera alta conascencia de valores entre dominio y clientes y dificulta garantizar invariantes. |
| **Patrón funcional `Result<T, E>` en Java** | Choca con el rollback declarativo de `@Transactional` en Spring (basado en `RuntimeException`) e introduce verbosidad innecesaria en el core Java. |

---

## 4. Consecuencias

- **Positivas:** dominio altamente cohesivo y legible, recuperación local donde corresponde (resiliencia en adaptadores) y contrato de errores consistente y versionable para Web y Bot de Discord.
- **Trade-offs asumidos:** el equipo debe mantener disciplinadamente el catálogo de `errorCode` documentado en `specs/openapi.yaml` para no romper clientes.
