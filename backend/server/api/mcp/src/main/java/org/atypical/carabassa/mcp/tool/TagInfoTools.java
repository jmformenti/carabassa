package org.atypical.carabassa.mcp.tool;

import org.atypical.carabassa.core.service.TagInfoService;
import org.atypical.carabassa.mcp.result.PageResult;
import org.atypical.carabassa.mcp.result.TagInfoResult;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

@Component
public class TagInfoTools {

    @Autowired
    private TagInfoService tagInfoService;

    @McpTool(name = "list_tag_infos", description = "List all tag metadata entries (alias, description, type, etc.).",
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
    public PageResult<TagInfoResult> listTagInfos(
            @McpToolParam(required = false, description = Pages.PAGE) Integer page,
            @McpToolParam(required = false, description = Pages.LONG_SIZE) Integer size) {
        return PageResult.of(tagInfoService.findAll(Pages.ofLong(page, size, Sort.by("id"))), TagInfoResult::of);
    }

    @McpTool(name = "get_tag_info", description = "Get a single tag info entry by ID.",
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
    public TagInfoResult getTagInfo(@McpToolParam(description = "Numeric tag info identifier.") Long tagInfoId) {
        return TagInfoResult.of(tagInfoService.findById(tagInfoId));
    }

}
