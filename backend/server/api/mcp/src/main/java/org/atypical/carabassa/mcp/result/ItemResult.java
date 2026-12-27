package org.atypical.carabassa.mcp.result;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;

import org.atypical.carabassa.core.model.IndexedItem;

import com.fasterxml.jackson.annotation.JsonInclude;

public record ItemResult(Long id, String type, String filename, String format, String hash, Instant creation,
        Instant modification, Instant archiveTime, long size,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<TagResult> tags) {

    public static ItemResult withoutTags(IndexedItem item) {
        return of(item, null);
    }

    public static ItemResult withTags(IndexedItem item) {
        return of(item, item.getTags().stream().map(TagResult::of)
                .sorted(Comparator.comparing(TagResult::name).thenComparing(TagResult::id)).toList());
    }

    private static ItemResult of(IndexedItem item, List<TagResult> tags) {
        return new ItemResult(item.getId(), item.getType().normalized(), item.getFilename(), item.getFormat(),
                item.getHash(), item.getCreation(), item.getModification(), item.getArchiveTime(), item.getSize(),
                tags);
    }

}
