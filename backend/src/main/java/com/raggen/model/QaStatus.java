package com.raggen.model;

public enum QaStatus {
    PENDING,
    APPROVED,
    REJECTED;

    public static QaStatus fromString(String value) {
        if (value == null || value.isBlank()) {
            return PENDING;
        }
        String normalized = value.trim().toUpperCase();
        for (QaStatus s : values()) {
            if (s.name().equals(normalized)) {
                return s;
            }
        }
        return PENDING;
    }
}
