package org.atypical.carabassa.mcp.result;

import org.atypical.carabassa.core.model.BoundingBox;
import org.atypical.carabassa.core.model.Tag;

import com.fasterxml.jackson.annotation.JsonInclude;

public record TagResult(Long id, String name, Object value,
        @JsonInclude(JsonInclude.Include.NON_NULL) BoxResult boundingBox) {

    public static TagResult of(Tag tag) {
        return new TagResult(tag.getId(), tag.getName(), tag.getValue(), BoxResult.of(tag.getBoundingBox()));
    }

    public record BoxResult(int minX, int minY, int width, int height) {

        private static BoxResult of(BoundingBox box) {
            return box == null ? null : new BoxResult(box.getMinX(), box.getMinY(), box.getWidth(), box.getHeight());
        }

    }

}
