package org.atypical.carabassa.core.component.indexer;

import org.atypical.carabassa.core.exception.DatasetBusyException;
import org.atypical.carabassa.core.exception.EntityExistsException;
import org.atypical.carabassa.core.exception.EntityNotFoundException;
import org.atypical.carabassa.core.model.Dataset;
import org.atypical.carabassa.core.model.IndexedItem;
import org.atypical.carabassa.core.model.ItemTagInfo;
import org.atypical.carabassa.core.model.SearchCriteria;
import org.atypical.carabassa.core.model.Tag;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface DatasetIndexer {

    /** Saves an item that has already been read from its file. */
    IndexedItem addItem(Dataset dataset, IndexedItem item);

    Long addItemTag(Dataset dataset, Long itemId, Tag tag) throws EntityNotFoundException;

    Dataset create(Dataset dataset) throws EntityExistsException;

    void delete(Dataset dataset);

    void deleteAll();

    void deleteItem(Dataset dataset, IndexedItem item);

    void deleteItemTag(Dataset dataset, Long itemId, Long tagId) throws EntityNotFoundException;

    /** Whether a photo is already in any dataset. */
    boolean existsItem(String hash);

    List<Dataset> findAll();

    Page<Dataset> findAll(Pageable pageable);

    Dataset findById(Long datasetId) throws EntityNotFoundException;

    Dataset findByName(String datasetName) throws EntityNotFoundException;

    IndexedItem findItemByHash(Dataset dataset, String hash) throws EntityNotFoundException;

    IndexedItem findItemById(Dataset dataset, Long itemId) throws EntityNotFoundException;

    Page<IndexedItem> findItems(Dataset dataset, SearchCriteria searchCriteria, Pageable pageable);

    /** Searches in every dataset. */
    Page<IndexedItem> findItems(SearchCriteria searchCriteria, Pageable pageable);

    Page<ItemTagInfo> findItemTagsByName(Dataset dataset, String tagName, Pageable pageable);

    Page<String> findDistinctTagValuesByName(Dataset dataset, String tagName, Pageable pageable);

    /**
     * Locks the dataset until the end of the transaction, and reads it again, so that its name is the current one. It does
     * not read its items.
     *
     * @throws DatasetBusyException when another transaction has it locked for longer than the database waits
     */
    Dataset lock(Long datasetId) throws EntityNotFoundException, DatasetBusyException;

    Dataset update(Dataset dataset);

    /** Replaces the automatic tags and what is read from the file, and keeps the rest of the tags. */
    IndexedItem updateItemMetadata(Dataset dataset, Long itemId, IndexedItem metadata) throws EntityNotFoundException;

}
