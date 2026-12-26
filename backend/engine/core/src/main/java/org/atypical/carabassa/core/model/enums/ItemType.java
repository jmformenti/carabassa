package org.atypical.carabassa.core.model.enums;

import java.util.HashMap;
import java.util.Map;

public enum ItemType {

    IMAGE("I"), VIDEO("V");

    private static final Map<String, ItemType> codes = new HashMap<>();

    static {
        for (ItemType type : values()) {
            codes.put(type.getCode(), type);
        }
    }

    private final String code;

    ItemType(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    public static ItemType fromCode(String code) {
        return codes.get(code);
    }

    public String normalized() {
        return this.name().toLowerCase();
    }

}
