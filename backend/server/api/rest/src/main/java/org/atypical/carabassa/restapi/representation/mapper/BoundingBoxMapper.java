package org.atypical.carabassa.restapi.representation.mapper;

import org.atypical.carabassa.core.model.BoundingBox;
import org.atypical.carabassa.core.model.impl.BoundingBoxImpl;
import org.atypical.carabassa.restapi.representation.model.BoundingBoxRepresentation;
import org.mapstruct.Mapper;

@Mapper
public interface BoundingBoxMapper {

    BoundingBoxRepresentation toRepresentation(BoundingBox boundingBox);

    static BoundingBox toEntity(BoundingBoxRepresentation source) {
        return source == null ? null
                : new BoundingBoxImpl(source.getMinX(), source.getMinY(), source.getWidth(), source.getHeight());
    }

}
