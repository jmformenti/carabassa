package org.atypical.carabassa.mcp.tool;

import org.apache.commons.lang3.StringUtils;
import org.atypical.carabassa.core.component.util.LocalizedMessage;
import org.atypical.carabassa.core.model.TagInfo;
import org.atypical.carabassa.core.model.enums.ValueType;
import org.atypical.carabassa.core.model.impl.TagInfoImpl;
import org.atypical.carabassa.core.service.TagInfoService;
import org.atypical.carabassa.mcp.result.IdResult;
import org.atypical.carabassa.mcp.result.PageResult;
import org.atypical.carabassa.mcp.result.TagInfoResult;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

@Component
public class TagInfoTools {

    private static final String TAG_INFO_ID = "Numeric tag info identifier.";

    @Autowired
    private TagInfoService tagInfoService;

    @Autowired
    private LocalizedMessage localizedMessage;

    @McpTool(name = "list_tag_infos", description = "List all tag metadata entries (alias, description, type, etc.).",
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
    public PageResult<TagInfoResult> listTagInfos(
            @McpToolParam(required = false, description = Pages.PAGE) Integer page,
            @McpToolParam(required = false, description = Pages.LONG_SIZE) Integer size) {
        return PageResult.of(tagInfoService.findAll(Pages.ofLong(page, size, Sort.by("id"))), TagInfoResult::of);
    }

    @McpTool(name = "get_tag_info", description = "Get a single tag info entry by ID.",
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
    public TagInfoResult getTagInfo(@McpToolParam(description = TAG_INFO_ID) Long tagInfoId) {
        return TagInfoResult.of(tagInfoService.findById(tagInfoId));
    }

    @McpTool(name = "create_tag_info", description = "Create a new tag info metadata entry.",
            annotations = @McpAnnotations(readOnlyHint = false, destructiveHint = false, openWorldHint = false))
    public IdResult createTagInfo(
            @McpToolParam(description = "Tag name this metadata applies to.") String tagName,
            @McpToolParam(required = false, description = "Human-readable description.") String description,
            @McpToolParam(required = false, description = "Display alias for the tag (must be unique).") String alias,
            @McpToolParam(required = false, description = "Whether the tag is internal/system use only "
                    + "(default false).") Boolean internal,
            @McpToolParam(required = false, description = "Whether items can be sorted by this tag "
                    + "(default false).") Boolean sortable,
            @McpToolParam(required = false, description = "Whether to show this tag in help/docs "
                    + "(default true).") Boolean showInHelp,
            @McpToolParam(required = false, description = "Type of its values (default STRING).") ValueType type) {
        TagInfo tagInfo = new TagInfoImpl();
        tagInfo.setShowInHelp(true);
        tagInfo.setType(ValueType.STRING);
        setGiven(tagInfo, tagName, description, alias, internal, sortable, showInHelp, type);
        return new IdResult(tagInfoService.create(tagInfo).getId());
    }

    @McpTool(name = "update_tag_info",
            description = "Update an existing tag info entry. What is not given does not change.",
            annotations = @McpAnnotations(readOnlyHint = false, destructiveHint = false, openWorldHint = false))
    public void updateTagInfo(@McpToolParam(description = TAG_INFO_ID) Long tagInfoId,
            @McpToolParam(required = false, description = "Tag name.") String tagName,
            @McpToolParam(required = false, description = "Human-readable description. An empty one removes it.") String description,
            @McpToolParam(required = false, description = "Display alias. An empty one removes it.") String alias,
            @McpToolParam(required = false, description = "Internal/system-only flag.") Boolean internal,
            @McpToolParam(required = false, description = "Sortable flag.") Boolean sortable,
            @McpToolParam(required = false, description = "Show in help flag.") Boolean showInHelp,
            @McpToolParam(required = false, description = "Type of its values.") ValueType type) {
        TagInfo current = tagInfoService.findById(tagInfoId);
        TagInfo changed = new TagInfoImpl();
        changed.setTagName(current.getTagName());
        changed.setDescription(current.getDescription());
        changed.setAlias(current.getAlias());
        changed.setInternal(current.getInternal());
        changed.setSortable(current.getSortable());
        changed.setShowInHelp(current.getShowInHelp());
        changed.setType(current.getType());
        setGiven(changed, tagName, description, alias, internal, sortable, showInHelp, type);
        tagInfoService.update(tagInfoId, changed);
    }

    @McpTool(name = "delete_tag_info", description = "Delete a tag info entry.",
            annotations = @McpAnnotations(readOnlyHint = false, destructiveHint = true, openWorldHint = false))
    public void deleteTagInfo(@McpToolParam(description = TAG_INFO_ID) Long tagInfoId) {
        tagInfoService.delete(tagInfoId);
    }

    /** What is null was not given, and stays as it is. */
    private void setGiven(TagInfo tagInfo, String tagName, String description, String alias, Boolean internal,
            Boolean sortable, Boolean showInHelp, ValueType type) {
        if (tagName != null) {
            Assert.hasLength(tagName, localizedMessage.getText("api.taginfo.tagName.notEmpty"));
            tagInfo.setTagName(tagName);
        }
        if (description != null) {
            tagInfo.setDescription(StringUtils.trimToNull(description));
        }
        if (alias != null) {
            tagInfo.setAlias(StringUtils.trimToNull(alias));
        }
        if (internal != null) {
            tagInfo.setInternal(internal);
        }
        if (sortable != null) {
            tagInfo.setSortable(sortable);
        }
        if (showInHelp != null) {
            tagInfo.setShowInHelp(showInHelp);
        }
        if (type != null) {
            tagInfo.setType(type);
        }
    }

}
