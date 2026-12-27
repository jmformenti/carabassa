package org.atypical.carabassa.mcp.result;

import java.time.Instant;

import org.atypical.carabassa.core.model.Dataset;

public record DatasetResult(Long id, String name, String description, Instant creation, Instant modification) {

    public static DatasetResult of(Dataset dataset) {
        return new DatasetResult(dataset.getId(), dataset.getName(), dataset.getDescription(), dataset.getCreation(),
                dataset.getModification());
    }

}
