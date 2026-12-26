package org.atypical.carabassa.restapi.representation.mapper;

import org.atypical.carabassa.core.model.IndexedItem;
import org.atypical.carabassa.core.model.enums.ItemType;
import org.atypical.carabassa.restapi.representation.model.ItemRepresentation;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(uses = TagMapper.class, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface ItemMapper {

    default String itemTypeConverter(ItemType value) {
        return value.normalized();
    }

    @Mapping(target = "tags", ignore = true)
    ItemRepresentation toBaseRepresentation(IndexedItem indexedItem);

    ItemRepresentation toRepresentation(IndexedItem indexedItem);

}
