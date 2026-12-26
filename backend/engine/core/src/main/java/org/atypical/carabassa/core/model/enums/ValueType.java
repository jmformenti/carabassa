package org.atypical.carabassa.core.model.enums;

import java.util.HashMap;
import java.util.Map;

public enum ValueType {
    STRING("S"), LONG("L"), DOUBLE("F"), DATE("D"), BOOLEAN("B");

    private final String code;

    private static final Map<String, ValueType> codes = new HashMap<>();

    static {
        for (ValueType valueType : values()) {
            codes.put(valueType.getCode(), valueType);
        }
    }

    ValueType(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    public static ValueType fromCode(String code) {
        return codes.get(code);
    }

    public static ValueType fromName(String name) {
        try {
            return valueOf(name);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid tag type: " + name);
        }
    }
}
