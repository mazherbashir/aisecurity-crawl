package com.raggen.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum AssertionType {
    ICONTAINS("icontains"),
    CONTAINS_ALL("contains-all"),
    LLM_RUBRIC("llm-rubric");

    private final String wireValue;

    AssertionType(String wireValue) {
        this.wireValue = wireValue;
    }

    @JsonValue
    public String getWireValue() {
        return wireValue;
    }

    @JsonCreator
    public static AssertionType fromString(String value) {
        if (value == null || value.isBlank()) {
            return LLM_RUBRIC;
        }
        String normalized = value.trim().toLowerCase().replace('_', '-');
        for (AssertionType type : values()) {
            if (type.wireValue.equals(normalized) || type.name().equalsIgnoreCase(value.trim())) {
                return type;
            }
        }
        return LLM_RUBRIC;
    }
}
