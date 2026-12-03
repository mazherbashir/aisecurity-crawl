package com.raggen.model;

public enum QaCategory {
    FRESHNESS_PROMO,
    FACTUAL,
    COMPARATIVE,
    NEGATIVE;

    public static QaCategory fromString(String value) {
        if (value == null || value.isBlank()) {
            return FACTUAL;
        }
        String normalized = value.trim().toUpperCase().replace('-', '_').replace(' ', '_');
        for (QaCategory cat : values()) {
            if (cat.name().equals(normalized)) {
                return cat;
            }
        }
        return FACTUAL;
    }
}
