package org.atypical.carabassa.core.component.item;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.atypical.carabassa.core.component.tagger.Tagger;
import org.atypical.carabassa.core.component.util.LocalizedMessage;
import org.atypical.carabassa.core.model.IndexedItem;
import org.atypical.carabassa.core.model.Tag;
import org.atypical.carabassa.core.model.enums.ItemType;
import org.atypical.carabassa.core.model.impl.IndexedItemImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

/**
 * Reads a photo or a video: its hash, format, size and date, and its automatic tags.
 */
@Component
public class ItemMetadataReader {

    private static final String ITEM_NOT_NULL_MESSAGE_KEY = "core.item.not_null";
    private static final String ITEM_BLANK_FILENAME_MESSAGE_KEY = "core.item.blank_filename";
    private static final String ITEM_CONTENT_NULL_MESSAGE_KEY = "core.item.content_null";
    private static final String ITEM_HASH_NULL_MESSAGE_KEY = "core.item.hash_null";
    private static final String ITEM_NOT_FILE_TYPE_MESSAGE_KEY = "core.item.not_file_type";
    private static final String ITEM_TYPE_NULL_MESSAGE_KEY = "core.item.type.not_null";
    private static final String METADATA_TAGGER_NOT_FOUND_MESSAGE_KEY = "core.item.metadata_tagger.not_found";

    private static final Pattern DATE_IN_FILENAME = Pattern.compile("\\d{8}_\\d{6}");
    private static final DateTimeFormatter DATE_IN_FILENAME_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    @Autowired
    private Map<String, Tagger> metadataTaggerByType;

    @Autowired
    private LocalizedMessage localizedMessage;

    /** The item is not saved: it has no id and no dataset. */
    public IndexedItem read(ItemType type, String originalFilename, Resource inputItem) throws IOException {
        Assert.notNull(inputItem, localizedMessage.getText(ITEM_NOT_NULL_MESSAGE_KEY));
        Assert.isTrue(StringUtils.isNotBlank(originalFilename),
                localizedMessage.getText(ITEM_BLANK_FILENAME_MESSAGE_KEY));
        try (InputStream content = inputItem.getInputStream()) {
            Assert.notNull(content, localizedMessage.getText(ITEM_CONTENT_NULL_MESSAGE_KEY));
        }
        Assert.notNull(type, localizedMessage.getText(ITEM_TYPE_NULL_MESSAGE_KEY));
        Tagger metadataTagger = metadataTaggerByType.get(type.normalized() + "MetadataTagger");
        Assert.notNull(metadataTagger, localizedMessage.getText(METADATA_TAGGER_NOT_FOUND_MESSAGE_KEY, type));

        IndexedItem item = new IndexedItemImpl();
        item.setType(type);
        item.setFilename(originalFilename);
        item.setTags(metadataTagger.getTags(inputItem));
        item.setHash(readHash(item));
        item.setArchiveTime(readArchiveTime(item));
        item.setFormat(readFormat(item));
        item.setSize(inputItem.contentLength());
        return item;
    }

    private String readHash(IndexedItem item) {
        String hash = item.getFirstTag(Tagger.TAG_HASH).getValue(String.class);
        Assert.notNull(hash, localizedMessage.getText(ITEM_HASH_NULL_MESSAGE_KEY));
        return hash;
    }

    private String readFormat(IndexedItem item) {
        Tag fileTypeTag = item.getFirstTag(Tagger.TAG_FILE_TYPE);
        Assert.isTrue(fileTypeTag != null && fileTypeTag.getValue() != null,
                localizedMessage.getText(ITEM_NOT_FILE_TYPE_MESSAGE_KEY));
        return fileTypeTag.getValue(String.class);
    }

    private Instant readArchiveTime(IndexedItem item) {
        Tag archiveTimeTag = item.getFirstTag(Tagger.TAG_ARCHIVE_TIME);
        return archiveTimeTag != null ? archiveTimeTag.getValue(Instant.class)
                : readDateInFilename(item.getFilename());
    }

    private Instant readDateInFilename(String filename) {
        Matcher matcher = DATE_IN_FILENAME.matcher(filename);
        if (!matcher.find()) {
            return null;
        }
        try {
            return LocalDateTime.parse(matcher.group(), DATE_IN_FILENAME_FORMAT).toInstant(ZoneOffset.UTC);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

}
