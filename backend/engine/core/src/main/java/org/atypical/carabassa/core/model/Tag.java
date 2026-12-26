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

    ValueType getValueType();

    /** An object of the type of the value: String, Long, Double, Boolean or Instant. */
    Object getValue();

    <T> T getValue(Class<T> clazz);

    /** The text of the value, to show it and to search by it. */
    String getTextValue();

    BoundingBox getBoundingBox();

    void setBoundingBox(BoundingBox boundingBox);

}
