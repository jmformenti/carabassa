package org.atypical.carabassa.core.component.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.Set;

import org.atypical.carabassa.core.component.tagger.Tagger;
import org.atypical.carabassa.core.component.util.LocalizedMessage;
import org.atypical.carabassa.core.model.IndexedItem;
import org.atypical.carabassa.core.model.Tag;
import org.atypical.carabassa.core.model.enums.ItemType;
import org.atypical.carabassa.core.model.impl.TagImpl;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.io.ByteArrayResource;

class ItemMetadataReaderTest {

    private static final Tag HASH = new TagImpl(Tagger.TAG_HASH, "0cc175b9c0f1b6a831c399e269772661");
    private static final Tag FILE_TYPE = new TagImpl(Tagger.TAG_FILE_TYPE, "jpeg");

    @Test
    void readHashAndFormat() throws IOException {
        IndexedItem item = read("a.jpg", Set.of(HASH, FILE_TYPE));

        assertEquals("0cc175b9c0f1b6a831c399e269772661", item.getHash());
        assertEquals("jpeg", item.getFormat());
    }

    @Test
    void fileWithoutHashOrFormat() {
        assertEquals("core.item.hash_null",
                assertThrows(IllegalArgumentException.class, () -> read("a.jpg", Set.of(FILE_TYPE))).getMessage());
        assertEquals("core.item.not_file_type",
                assertThrows(IllegalArgumentException.class, () -> read("a.jpg", Set.of(HASH))).getMessage());
    }

    @Test
    void readDateInFilename() throws IOException {
        Set<Tag> tags = Set.of(HASH, FILE_TYPE);

        // the name has the local time, which is 2 hours more than in UTC in summer, and 1 in winter
        assertEquals(Instant.parse("2020-08-07T21:30:00Z"), read("IMG_20200807_233000.jpg", tags).getArchiveTime());
        assertEquals(Instant.parse("2020-01-07T22:30:00Z"), read("IMG_20200107_233000.jpg", tags).getArchiveTime());
        assertNull(read("IMG_20201307_233000.jpg", tags).getArchiveTime());
        assertNull(read("a.jpg", tags).getArchiveTime());
    }

    /** Reads a file whose tagger gives these tags. The messages are their keys. */
    private IndexedItem read(String filename, Set<Tag> tags) throws IOException {
        StaticMessageSource messages = new StaticMessageSource();
        messages.setUseCodeAsDefaultMessage(true);
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(
                    new MapPropertySource("test", Map.of("carabassa.default-tz", "Europe/Andorra")));
            context.registerBean("messageSource", StaticMessageSource.class, () -> messages);
            context.registerBean("imageMetadataTagger", Tagger.class, () -> content -> tags);
            context.register(LocalizedMessage.class, ItemMetadataReader.class);
            context.refresh();
            return context.getBean(ItemMetadataReader.class)
                    .read(ItemType.IMAGE, filename, new ByteArrayResource("a".getBytes()));
        }
    }

}
