package org.atypical.carabassa.restapi.representation.mapper;

import org.atypical.carabassa.core.model.Dataset;
import org.atypical.carabassa.core.model.impl.DatasetImpl;
import org.atypical.carabassa.restapi.representation.model.DatasetEditableRepresentation;
import org.atypical.carabassa.restapi.representation.model.DatasetEntityRepresentation;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface DatasetMapper {

    DatasetEntityRepresentation toRepresentation(Dataset dataset);

    default Dataset toEntity(DatasetEditableRepresentation source) {
        Dataset dataset = new DatasetImpl(source.getName());
        dataset.setDescription(source.getDescription());
        return dataset;
    }

}
