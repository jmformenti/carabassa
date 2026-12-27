package org.atypical.carabassa.mcp.tool;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URLConnection;
import java.util.Base64;
import java.util.function.Function;

import org.atypical.carabassa.core.exception.EntityNotFoundException;
import org.atypical.carabassa.core.model.Dataset;
import org.atypical.carabassa.core.model.IndexedItem;
import org.atypical.carabassa.core.search.SearchCriteriaParser;
import org.atypical.carabassa.core.service.DatasetService;
import org.atypical.carabassa.mcp.result.ItemExistsResult;
import org.atypical.carabassa.mcp.result.ItemResult;
import org.atypical.carabassa.mcp.result.ItemTagResult;
import org.atypical.carabassa.mcp.result.PageResult;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.ImageContent;

@Component
public class ItemTools {

    private static final String ITEM_ID = "Numeric item identifier.";
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "archiveTime", "id");

    @Autowired
    private DatasetService datasetService;

    @McpTool(name = "list_items", description = """
            List items in a dataset with optional search and pagination, the newest first.

            Search query syntax (space-separated terms are AND-ed; no OR or grouping):

              tag:value           Equals.            e.g. person:Maria
              tag>value           Greater than.      e.g. year>2020
              tag<value           Less than.
              tag>=value          Greater or equal.
              tag<=value          Less or equal.
              "value with spaces" Quote multi-word values. Inside the quotes, write \\" for
                                  a quote and \\\\ for a backslash.
              on:<date>           Exact date.        YYYY, YYYY-MM or YYYY-MM-DD
              from:<date>         Range start date.  same formats
              to:<date>           Range end date.    same formats
              type:I              Photos only.
              type:V              Videos only.

            Tips:
              - Call list_tag_infos to discover available tag names (person, year, location...).
              - Call list_tag_values to verify exact values for a given tag
                (e.g. exact spelling of a person's name) before composing the query.
              - For either-of conditions, pick the most likely value or call list_items
                twice with separate queries.
              - Use type: only when the user explicitly distinguishes photos vs. videos.""",
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
    public PageResult<ItemResult> listItems(
            @McpToolParam(description = DatasetTools.DATASET_ID) Long datasetId,
            @McpToolParam(required = false, description = "Optional search, with the syntax above.") String search,
            @McpToolParam(required = false, description = "Include all the tags of each item (default false). "
                    + "They can be many: a photo of a camera has more than 80.") Boolean includeTags,
            @McpToolParam(required = false, description = Pages.PAGE) Integer page,
            @McpToolParam(required = false, description = Pages.SIZE) Integer size) {
        Page<IndexedItem> items = datasetService.findItems(datasetService.findById(datasetId),
                SearchCriteriaParser.parse(search), Pages.of(page, size, NEWEST_FIRST));
        return PageResult.of(items, Boolean.TRUE.equals(includeTags) ? ItemResult::withTags : ItemResult::withoutTags);
    }

    @McpTool(name = "get_item", description = "Get full details of a single item, including all its tags.",
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
    public ItemResult getItem(@McpToolParam(description = DatasetTools.DATASET_ID) Long datasetId,
            @McpToolParam(description = ITEM_ID) Long itemId) {
        return ItemResult.withTags(datasetService.findItemById(datasetService.findById(datasetId), itemId));
    }

    @McpTool(name = "get_item_thumbnail",
            description = "See an item: returns its thumbnail as an image. For a video, it is one of its frames.",
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
    public CallToolResult getItemThumbnail(@McpToolParam(description = DatasetTools.DATASET_ID) Long datasetId,
            @McpToolParam(description = ITEM_ID) Long itemId) throws IOException {
        Dataset dataset = datasetService.findById(datasetId);
        byte[] image = datasetService.getStoredItemThumbnail(dataset, datasetService.findItemById(dataset, itemId))
                .getContent();
        // an ImageContent that is returned directly reaches the agent as text
        return CallToolResult.builder()
                .addContent(ImageContent.builder(Base64.getEncoder().encodeToString(image), typeOf(image)).build())
                .build();
    }

    @McpTool(name = "item_exists_by_hash",
            description = "Check whether an item with the given hash exists in the dataset, and which one it is.",
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
    public ItemExistsResult itemExistsByHash(@McpToolParam(description = DatasetTools.DATASET_ID) Long datasetId,
            @McpToolParam(description = "MD5 hash of the file.") String fileHash) {
        Dataset dataset = datasetService.findById(datasetId);
        try {
            return new ItemExistsResult(true, datasetService.findItemByHash(dataset, fileHash).getId());
        } catch (EntityNotFoundException e) {
            return new ItemExistsResult(false, null);
        }
    }

    @McpTool(name = "list_items_by_tag", description = "List items that have a specific tag name, with pagination.",
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
    public PageResult<ItemTagResult> listItemsByTag(
            @McpToolParam(description = DatasetTools.DATASET_ID) Long datasetId,
            @McpToolParam(description = "Tag name to filter by.") String tagName,
            @McpToolParam(required = false, description = Pages.PAGE) Integer page,
            @McpToolParam(required = false, description = Pages.SIZE) Integer size) {
        return PageResult.of(datasetService.findItemTagsByName(datasetService.findById(datasetId), tagName,
                Pages.of(page, size, Sort.unsorted())), ItemTagResult::of);
    }

    @McpTool(name = "list_tag_values", description = "List all distinct values for a given tag name in a dataset.",
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
    public PageResult<String> listTagValues(
            @McpToolParam(description = DatasetTools.DATASET_ID) Long datasetId,
            @McpToolParam(description = "Tag name to retrieve distinct values for.") String tagName,
            @McpToolParam(required = false, description = Pages.PAGE) Integer page,
            @McpToolParam(required = false, description = Pages.LONG_SIZE) Integer size) {
        return PageResult.of(datasetService.findDistinctValuesByTagName(datasetService.findById(datasetId), tagName,
                Pages.ofLong(page, size, Sort.unsorted())), Function.identity());
    }

    /** Not always a JPEG: the thumbnails of PNG and GIF photos keep their format, and a model rejects a wrong type. */
    private static String typeOf(byte[] image) throws IOException {
        String type = URLConnection.guessContentTypeFromStream(new ByteArrayInputStream(image));
        return type == null ? "image/jpeg" : type;
    }

}
