package org.atypical.carabassa.indexer.rdbms.entity;

import org.apache.commons.lang3.builder.ToStringBuilder;
import org.atypical.carabassa.core.model.BoundingBox;
import org.atypical.carabassa.core.model.Tag;
import org.atypical.carabassa.core.model.enums.ValueType;
import org.atypical.carabassa.indexer.rdbms.entity.converter.ValueTypeConverter;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.Instant;

import jakarta.persistence.CascadeType;

@Entity
@Table(
        name = "TAG",
        indexes = {
                @Index(name = "idx_tag_name_item_id", columnList = "NAME, ITEM_ID")
        }
)
@SequenceGenerator(name = "tag_id_gen", sequenceName = "tag_sequence", allocationSize = 1)
public class TagEntity implements Tag {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO, generator = "tag_id_gen")
    private Long id;

    @Column(nullable = false)
    private String name;
    private Instant creation;

    @Column(length = 1)
    @Convert(converter = ValueTypeConverter.class)
    private ValueType valueType;

    @Column(length = ValueType.MAX_TEXT_LENGTH)
    private String textValue;
    private Instant dateValue;
    private Long longValue;
    private Double doubleValue;
    private Boolean booleanValue;

    @Column(name = "ITEM_ID", insertable = false, updatable = false)
    private Long itemId;

    @OneToOne(targetEntity = BoundingBoxEntity.class, cascade = CascadeType.ALL)
    private BoundingBox boundingBox;

    public TagEntity() {
        super();
    }

    public TagEntity(Tag tag) {
        super();
        this.id = tag.getId();
        this.name = tag.getName();
        this.valueType = tag.getValueType();
        this.textValue = tag.getTextValue();
        switch (this.valueType) {
            case LONG -> this.longValue = tag.getValue(Long.class);
            case DOUBLE -> this.doubleValue = tag.getValue(Double.class);
            case BOOLEAN -> this.booleanValue = tag.getValue(Boolean.class);
            case DATE -> this.dateValue = tag.getValue(Instant.class);
            default -> { /* the text is already its value */ }
        }
        this.boundingBox = tag.getBoundingBox() == null ? null : new BoundingBoxEntity(tag.getBoundingBox());
    }

    @PrePersist
    public void onPrePersist() {
        this.creation = Instant.now();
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
    public String getName() {
        return name;
    }

    @Override
    public void setName(String name) {
        this.name = name;
    }

    @Override
    public Instant getCreation() {
        return creation;
    }

    @Override
    public ValueType getValueType() {
        return valueType;
    }

    @Override
    public String getTextValue() {
        return textValue;
    }

    public Instant getDateValue() {
        return dateValue;
    }

    public Long getLongValue() {
        return longValue;
    }

    public Double getDoubleValue() {
        return doubleValue;
    }

    public Boolean getBooleanValue() {
        return booleanValue;
    }

    public Long getItemId() {
        return itemId;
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
    public Object getValue() {
        switch (valueType) {
            case STRING:
                return this.textValue;
            case LONG:
                return this.longValue;
            case DOUBLE:
                return this.doubleValue;
            case BOOLEAN:
                return this.booleanValue;
            case DATE:
                return this.dateValue;
            default:
                return this.textValue;
        }
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T> T getValue(Class<T> clazz) {
        return (T) getValue();
    }

    @Override
    public int hashCode() {
        final int prime = 31;
        int result = 1;
        result = prime * result + ((booleanValue == null) ? 0 : booleanValue.hashCode());
        result = prime * result + ((boundingBox == null) ? 0 : boundingBox.hashCode());
        result = prime * result + ((dateValue == null) ? 0 : dateValue.hashCode());
        result = prime * result + ((doubleValue == null) ? 0 : doubleValue.hashCode());
        result = prime * result + ((longValue == null) ? 0 : longValue.hashCode());
        result = prime * result + ((name == null) ? 0 : name.hashCode());
        result = prime * result + ((textValue == null) ? 0 : textValue.hashCode());
        result = prime * result + ((valueType == null) ? 0 : valueType.hashCode());
        return result;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj)
            return true;
        if (obj == null)
            return false;
        if (getClass() != obj.getClass())
            return false;
        TagEntity other = (TagEntity) obj;
        if (booleanValue == null) {
            if (other.booleanValue != null)
                return false;
        } else if (!booleanValue.equals(other.booleanValue))
            return false;
        if (boundingBox == null) {
            if (other.boundingBox != null)
                return false;
        } else if (!boundingBox.equals(other.boundingBox))
            return false;
        if (dateValue == null) {
            if (other.dateValue != null)
                return false;
        } else if (!dateValue.equals(other.dateValue))
            return false;
        if (doubleValue == null) {
            if (other.doubleValue != null)
                return false;
        } else if (!doubleValue.equals(other.doubleValue))
            return false;
        if (longValue == null) {
            if (other.longValue != null)
                return false;
        } else if (!longValue.equals(other.longValue))
            return false;
        if (name == null) {
            if (other.name != null)
                return false;
        } else if (!name.equals(other.name))
            return false;
        if (textValue == null) {
            if (other.textValue != null)
                return false;
        } else if (!textValue.equals(other.textValue))
            return false;
        if (valueType != other.valueType)
            return false;
        return true;
    }

    public String toString() {
        return ToStringBuilder.reflectionToString(this);
    }

}
