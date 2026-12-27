package org.atypical.carabassa.mcp.tool;

import java.io.IOException;

import org.apache.commons.lang3.StringUtils;
import org.atypical.carabassa.core.model.Dataset;
import org.atypical.carabassa.core.model.impl.DatasetImpl;
import org.atypical.carabassa.core.service.DatasetService;
import org.atypical.carabassa.mcp.result.DatasetResult;
import org.atypical.carabassa.mcp.result.IdResult;
import org.atypical.carabassa.mcp.result.PageResult;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

@Component
public class DatasetTools {

    static final String DATASET_ID = "Numeric dataset identifier.";

    @Autowired
    private DatasetService datasetService;

    @McpTool(name = "list_datasets", description = "List all datasets with pagination.",
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
    public PageResult<DatasetResult> listDatasets(
            @McpToolParam(required = false, description = Pages.PAGE) Integer page,
            @McpToolParam(required = false, description = Pages.SIZE) Integer size) {
        return PageResult.of(datasetService.findAll(Pages.of(page, size, Sort.by("id"))), DatasetResult::of);
    }

    @McpTool(name = "get_dataset", description = "Get a dataset by its numeric ID.",
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
    public DatasetResult getDataset(@McpToolParam(description = DATASET_ID) Long datasetId) {
        return DatasetResult.of(datasetService.findById(datasetId));
    }

    @McpTool(name = "get_dataset_by_name", description = "Get a dataset by its name.",
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
    public DatasetResult getDatasetByName(@McpToolParam(description = "Dataset name.") String datasetName) {
        return DatasetResult.of(datasetService.findByName(datasetName));
    }

    @McpTool(name = "create_dataset", description = "Create a new dataset.",
            annotations = @McpAnnotations(readOnlyHint = false, destructiveHint = false, openWorldHint = false))
    public IdResult createDataset(
            @McpToolParam(description = "Dataset name (must be unique): letters, digits, \"-\" and \"_\".") String name,
            @McpToolParam(required = false, description = "Optional description.") String description)
            throws IOException {
        return new IdResult(datasetService.create(toDataset(name, StringUtils.trimToNull(description))).getId());
    }

    @McpTool(name = "update_dataset",
            description = "Update an existing dataset's name or description. What is not given does not change.",
            annotations = @McpAnnotations(readOnlyHint = false, destructiveHint = false, openWorldHint = false))
    public void updateDataset(@McpToolParam(description = DATASET_ID) Long datasetId,
            @McpToolParam(required = false, description = "New dataset name.") String name,
            @McpToolParam(required = false, description = "New description. An empty one removes it.") String description)
            throws IOException {
        Dataset current = datasetService.findById(datasetId);
        String currentName = current.getName();
        Dataset changed = toDataset(name == null ? currentName : name,
                description == null ? current.getDescription() : StringUtils.trimToNull(description));
        changed.setId(datasetId);
        datasetService.update(currentName, changed);
    }

    @McpTool(name = "delete_dataset", description = "Delete a dataset and all its items.",
            annotations = @McpAnnotations(readOnlyHint = false, destructiveHint = true, openWorldHint = false))
    public void deleteDataset(@McpToolParam(description = DATASET_ID) Long datasetId) throws IOException {
        datasetService.delete(datasetService.findById(datasetId));
    }

    private Dataset toDataset(String name, String description) {
        Dataset dataset = new DatasetImpl(name);
        dataset.setDescription(description);
        return dataset;
    }

}
