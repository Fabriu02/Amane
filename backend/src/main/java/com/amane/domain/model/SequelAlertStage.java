package com.amane.domain.model;

/**
 * Idempotent lifecycle stages for sequel alert notifications (ADR-009, F-NOT-001, RN-043).
 */
public enum SequelAlertStage {
    ANNOUNCED,
    AIRING
}
