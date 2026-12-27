package com.amane.domain.model;

/**
 * Supported localization languages for natural-language explanations (ADR-009, RN-037).
 */
public enum ExplanationLanguage {
    ES,
    EN;

    public static ExplanationLanguage fromHeader(String acceptLanguage) {
        if (acceptLanguage != null && acceptLanguage.trim().toLowerCase().startsWith("en")) {
            return EN;
        }
        return ES;
    }
}
