# ADR-008: Versionado de API y estrategia de testing automatizado

- **Estado:** Aceptado
- **Fecha:** 2026-12-23
- **Fase SDD:** Fase 1 — Arquitectura (SDD II)
- **Relacionado con:** [ADR-003](./ADR-003-cache-sincronizacion-y-resiliencia.md), [ADR-005](./ADR-005-modelo-datos-postgresql-3nf.md), [ADR-006](./ADR-006-manejo-de-errores-dominio-y-rfc9457.md), [ADR-007](./ADR-007-seguridad-oidc-autorizacion-y-rate-limiting.md)
- **Requisitos trazables:** Todas las `RN-001..RN-043` y criterios `Given/When/Then` de `requirements.md`

---

## 1. Contexto

Amane sigue un enfoque **API-First** y **Arquitectura Hexagonal** con múltiples clientes planificados (Web V1.0 y Bot de Discord V2.0). Se requiere una política clara de evolución de contratos sin romper clientes existentes y una estrategia de verificación automatizada que asegure el cumplimiento real de las 43 reglas de negocio y el aislamiento del dominio en Java / Spring Boot.

---

## 2. Decisión

### 2.1 Versionado y convenciones de API (`Amane/specs/openapi.yaml`)
- **Especificación formal:** **OpenAPI 3.1** como fuente única de verdad de los contratos HTTP.
- **Versionado en URI por versión mayor:** todas las rutas públicas y protegidas viven bajo `/api/v1/...`.
  - **Cambios compatibles (aditivos):** nuevos endpoints, campos opcionales en respuestas o nuevos filtros evolucionan dentro de `v1`.
  - **Cambios incompatibles (*breaking changes*):** se introducen en `/api/v2/...` manteniendo convivencia temporal con `v1` y señalizando deprecaciones con cabeceras estándar `Deprecation` y `Sunset`.
- **Convenciones uniformes:**
  - Identificadores de recurso en ruta: `UUIDv7` (`ADR-002`).
  - Fechas y horas: ISO-8601 en UTC con sufijo `Z` (`ADR-004`).
  - Paginación estándar: parámetros `page` (0-indexed) y `size` (máximo 50), envoltorio `{ content, page, size, totalElements, totalPages }`.
  - Errores: `application/problem+json` siguiendo RFC 9457 (`ADR-006`).

### 2.2 Estrategia de testing automatizado (Pirámide Hexagonal)
Cada criterio `Given/When/Then` de `requirements.md` debe tener cobertura automatizada en el nivel correspondiente:

1. **Tests Unitarios de Dominio y Casos de Uso (base de la pirámide — JUnit 5 + AssertJ + Mockito):**
   - Sin levantar contexto de Spring (ejecución en milisegundos).
   - Verifican entidades, invariantes y las 43 reglas `RN-001..043` (incluyendo cálculo bayesiano `RN-012`, scoring de afinidad `RN-036..038`, emisión abierta `RN-039..040`, formatos `RN-041..043` y jerarquía de excepciones `ADR-006`).
2. **Tests de Integración de Adaptadores (Testcontainers + WireMock):**
   - **Persistencia:** PostgreSQL 16 real en contenedor efímero (Testcontainers) validando migraciones Flyway, índices `pg_trgm`, constraints 3FN (`ADR-005`) y concurrencia Optimistic Locking en `anime_entries`.
   - **Catálogo externo:** **WireMock** contra `AniListCatalogAdapter` simulando `200`, `429` (`Retry-After`), `503` y timeouts para probar `Resilience4j`, rate limiter de 25 req/min y fallback a búsqueda local (`ADR-003`).
   - **Email:** adaptador `EmailSender` (SES) probado con mock/stub verificando que fallos de envío jamás revierten transacciones de dominio (`RN-019`).
3. **Tests de Contrato y Seguridad Web (`MockMvc` + JWT mockeado + validación OpenAPI):**
   - Verifican matriz de autorización (`GUEST`, `PENDING_ONBOARDING`, `ACTIVE`, `PENDING_DELETION`), privacidad (`RN-024..025`), bloqueos silenciosos `404` (`RN-031`), rate limit `429` (`RN-034`), cabeceras `Retry-After` y conformidad de esquemas con `specs/openapi.yaml`.
4. **Tests de Arquitectura (`ArchUnit`):**
   - Ejecutados en cada build de CI para verificar automáticamente que `domain` no importa `org.springframework.*`, `jakarta.persistence.*` ni clases de `infrastructure`/`adapters`.

### 2.3 Cobertura objetivo en CI (JaCoCo)
- **Paquetes `domain` + `application`:** cobertura mínima **≥ 90%** de líneas y ramas.
- **Cobertura global del backend:** mínimo **≥ 80%**.
- El pipeline de CI falla automáticamente si no se cumplen los umbrales de JaCoCo o las reglas de `ArchUnit`.

---

## 3. Consecuencias

- **Positivas:** evolución segura de contratos para Web y Bot de Discord; retroalimentación rápida en tests de dominio y verificación real de SQL/PostgreSQL y resiliencia externa sin depender de internet en CI.
- **Trade-offs asumidos:** los tests de integración requieren Docker disponible en el entorno local y en CI para Testcontainers.
