package org.atypical.carabassa.indexer.rdbms.component;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.atypical.carabassa.core.model.Dataset;
import org.atypical.carabassa.core.model.impl.DatasetImpl;
import org.atypical.carabassa.indexer.rdbms.repository.IndexedItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * H2 returns the tags by item and then by tag even without an order, so the order is checked in the query that is asked
 * for.
 */
class DatasetDbIndexerTest {

    private final IndexedItemRepository repository = mock(IndexedItemRepository.class);
    private final DatasetDbIndexer indexer = new DatasetDbIndexer();
    private final Dataset dataset = new DatasetImpl();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(indexer, "indexedItemRepository", repository);
        dataset.setId(1L);
        when(repository.findItemTagsByName(eq(1L), eq("person"), any(Pageable.class)))
                .thenReturn(new PageImpl<Object[]>(List.of()));
    }

    private Pageable askedPageable() {
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findItemTagsByName(eq(1L), eq("person"), captor.capture());
        return captor.getValue();
    }

    @Test
    void itemTagsHaveAnOrderWhenTheRequestHasNone() {
        indexer.findItemTagsByName(dataset, "person", PageRequest.of(2, 5));

        Pageable asked = askedPageable();
        assertEquals(Sort.by("id", "t.id"), asked.getSort());
        assertEquals(2, asked.getPageNumber());
        assertEquals(5, asked.getPageSize());
    }

    @Test
    void itemTagsKeepTheOrderOfTheRequest() {
        Sort sort = Sort.by(Sort.Direction.DESC, "t.id");
        indexer.findItemTagsByName(dataset, "person", PageRequest.of(0, 5, sort));

        assertEquals(sort, askedPageable().getSort());
    }
}
