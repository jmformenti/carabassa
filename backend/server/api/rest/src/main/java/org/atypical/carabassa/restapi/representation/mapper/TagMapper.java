package org.atypical.carabassa.restapi.representation.mapper;

import org.atypical.carabassa.core.model.Tag;
import org.atypical.carabassa.core.model.enums.ValueType;
import org.atypical.carabassa.core.model.impl.TagImpl;
import org.atypical.carabassa.restapi.representation.model.TagEditableRepresentation;
import org.atypical.carabassa.restapi.representation.model.TagEntityRepresentation;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(uses = BoundingBoxMapper.class, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface TagMapper {

    default Tag toEntity(TagEditableRepresentation source) {
        ValueType type = source.getType() == null ? null : ValueType.fromName(source.getType());
        return new TagImpl(source.getName(), source.getValue(), type, BoundingBoxMapper.toEntity(source.getBoundingBox()));
    }

    TagEntityRepresentation toRepresentation(Tag tag);

}
