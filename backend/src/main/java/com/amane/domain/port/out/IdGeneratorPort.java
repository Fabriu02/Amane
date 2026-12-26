package com.amane.domain.port.out;

import java.util.UUID;

/**
 * Outbound port for generating canonical internal UUIDv7 identifiers (ADR-002).
 */
public interface IdGeneratorPort {

    UUID nextId();
}
