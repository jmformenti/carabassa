package org.atypical.carabassa.core.component.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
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
import org.springframework.core.io.ByteArrayResource;

class ItemMetadataReaderTest {

    private static final Tag HASH = new TagImpl(Tagger.TAG_HASH, "0cc175b9c0f1b6a831c399e269772661");
    private static final Tag FILE_TYPE = new TagImpl(Tagger.TAG_FILE_TYPE, "jpeg");

    @Test
    void readHashAndFormat() throws IOException {
        IndexedItem item = read(Set.of(HASH, FILE_TYPE));

        assertEquals("0cc175b9c0f1b6a831c399e269772661", item.getHash());
        assertEquals("jpeg", item.getFormat());
    }

    @Test
    void fileWithoutHashOrFormat() {
        assertEquals("core.item.hash_null",
                assertThrows(IllegalArgumentException.class, () -> read(Set.of(FILE_TYPE))).getMessage());
        assertEquals("core.item.not_file_type",
                assertThrows(IllegalArgumentException.class, () -> read(Set.of(HASH))).getMessage());
    }

    /** Reads a file whose tagger gives these tags. The messages are their keys. */
    private IndexedItem read(Set<Tag> tags) throws IOException {
        StaticMessageSource messages = new StaticMessageSource();
        messages.setUseCodeAsDefaultMessage(true);
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.registerBean("messageSource", StaticMessageSource.class, () -> messages);
            context.registerBean("imageMetadataTagger", Tagger.class, () -> content -> tags);
            context.register(LocalizedMessage.class, ItemMetadataReader.class);
            context.refresh();
            return context.getBean(ItemMetadataReader.class)
                    .read(ItemType.IMAGE, "a.jpg", new ByteArrayResource("a".getBytes()));
        }
    }

}
