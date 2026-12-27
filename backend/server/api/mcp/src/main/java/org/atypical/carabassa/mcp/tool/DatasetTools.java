package org.atypical.carabassa.mcp.tool;

import org.atypical.carabassa.core.service.DatasetService;
import org.atypical.carabassa.mcp.result.DatasetResult;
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

}
