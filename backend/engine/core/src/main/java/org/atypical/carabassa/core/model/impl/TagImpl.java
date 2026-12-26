package org.atypical.carabassa.core.model.impl;

import org.atypical.carabassa.core.model.BoundingBox;
import org.atypical.carabassa.core.model.Tag;
import org.atypical.carabassa.core.model.enums.ValueType;

import java.time.Instant;
import java.util.Objects;

public class TagImpl implements Tag {

    private Long id;
    private String name;
    private Instant creation;
    private Object value;
    private ValueType valueType;
    private BoundingBox boundingBox;

    public TagImpl(String name, Object value) {
        this(name, value, null, null);
    }

    /** Without a type, it is the one of the value. */
    public TagImpl(String name, Object value, ValueType valueType, BoundingBox boundingBox) {
        super();
        this.name = name;
        if (value != null) {
            this.valueType = valueType == null ? ValueType.of(value) : valueType;
            this.value = this.valueType.convert(value);
        }
        this.boundingBox = boundingBox;
    }

    public TagImpl(Tag tag) {
        this(tag.getName(), tag.getValue(), tag.getValueType(), tag.getBoundingBox());
        this.id = tag.getId();
        this.creation = tag.getCreation();
    }

    @Override
    public Long getId() {
        return id;
    }

    @Override
    public void setId(Long id) {
        this.id = id;
    }

    @Override
    public Instant getCreation() {
        return creation;
    }

    public void setCreation(Instant creation) {
        this.creation = creation;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public void setName(String name) {
        this.name = name;
    }

    @Override
    public ValueType getValueType() {
        return valueType;
    }

    @Override
    public Object getValue() {
        return value;
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T> T getValue(Class<T> clazz) {
        return (T) value;
    }

    @Override
    public String getTextValue() {
        return value == null ? null : valueType.toText(value);
    }

    @Override
    public BoundingBox getBoundingBox() {
        return boundingBox;
    }

    @Override
    public void setBoundingBox(BoundingBox boundingBox) {
        this.boundingBox = boundingBox;
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, valueType, value, boundingBox);
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof TagImpl other && Objects.equals(name, other.name) && valueType == other.valueType
                && Objects.equals(value, other.value) && Objects.equals(boundingBox, other.boundingBox);
    }

}
