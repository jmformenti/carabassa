package org.atypical.carabassa.restapi.representation.mapper;

import org.atypical.carabassa.core.model.TagInfo;
import org.atypical.carabassa.core.model.impl.TagInfoImpl;
import org.atypical.carabassa.restapi.representation.model.TagInfoEditableRepresentation;
import org.atypical.carabassa.restapi.representation.model.TagInfoEntityRepresentation;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface TagInfoMapper {

    @BeanMapping(resultType = TagInfoImpl.class)
    TagInfo toEntity(TagInfoEditableRepresentation tagInfoEditableRepresentation);

    TagInfoEntityRepresentation toRepresentation(TagInfo tagInfo);

}
