package org.atypical.carabassa.core.model;

import org.atypical.carabassa.core.model.enums.ValueType;

import java.time.Instant;

public interface Tag {
    String FAVORITE_NAME = "favorite";

    Long getId();

    void setId(Long id);

    Instant getCreation();

    String getName();

    void setName(String name);

    /** The type asked for the value, or null to deduce it from the value. */
    default ValueType getValueType() {
        return null;
    }

    Object getValue();

    <T> T getValue(Class<T> clazz);

    void setValue(Object value);

    BoundingBox getBoundingBox();

    void setBoundingBox(BoundingBox boundingBox);

}
