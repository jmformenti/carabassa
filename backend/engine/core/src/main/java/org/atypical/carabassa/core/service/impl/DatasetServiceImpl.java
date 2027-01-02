package org.atypical.carabassa.core.service.impl;

import org.apache.commons.lang3.StringUtils;
import org.atypical.carabassa.core.component.indexer.DatasetIndexer;
import org.atypical.carabassa.core.component.item.ItemMetadataReader;
import org.atypical.carabassa.core.component.item.TagAliasResolver;
import org.atypical.carabassa.core.component.storage.DatasetStorage;
import org.atypical.carabassa.core.component.util.LocalizedMessage;
import org.atypical.carabassa.core.exception.EntityExistsException;
import org.atypical.carabassa.core.exception.EntityNotFoundException;
import org.atypical.carabassa.core.model.Dataset;
import org.atypical.carabassa.core.model.IndexedItem;
import org.atypical.carabassa.core.model.ItemTagInfo;
import org.atypical.carabassa.core.model.SearchCriteria;
import org.atypical.carabassa.core.model.StoredItem;
import org.atypical.carabassa.core.model.StoredItemThumbnail;
import org.atypical.carabassa.core.model.Tag;
import org.atypical.carabassa.core.model.enums.ItemType;
import org.atypical.carabassa.core.model.impl.DatasetImpl;
import org.atypical.carabassa.core.model.impl.IndexedItemImpl;
import org.atypical.carabassa.core.model.impl.SearchCriteriaImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * What writes does it in one transaction, with the database first and the files after: a change in the database can be
 * undone, but a file that has been moved cannot.
 * <p>
 * What changes the files of a dataset locks it first, and takes its name from there: the one that comes from outside
 * may be old, and the folder is found by the name.
 */
@Service
public class DatasetServiceImpl implements org.atypical.carabassa.core.service.DatasetService {

    private static final String DATASET_NAME_NOT_VALID_MESSAGE_KEY = "core.dataset.name_not_valid";
    private static final String ITEM_EXISTS_MESSAGE_KEY = "core.item.exists";
    private static final String TAG_NULL_MESSAGE_KEY = "core.tag.null";
    private static final String TAG_NAME_NULL_MESSAGE_KEY = "core.tag.name_null";
    private static final String TAG_VALUE_NULL_MESSAGE_KEY = "core.tag.value_null";

    private static final String REGEX_DATASET_NAME = "[a-zA-Z0-9_-]+";

    @Autowired
    private DatasetIndexer datasetIndexer;

    @Autowired
    private DatasetStorage datasetStorage;

    @Autowired
    private ItemMetadataReader itemMetadataReader;

    @Autowired
    private TagAliasResolver tagAliasResolver;

    @Autowired
    private LocalizedMessage localizedMessage;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IndexedItem addItem(Dataset dataset, ItemType type, String originalFilename, Resource inputItem)
            throws IOException, EntityExistsException {
        // reading the file is slow, and does not need the lock
        IndexedItem newItem = itemMetadataReader.read(type, originalFilename, inputItem);
        Dataset lockedDataset = datasetIndexer.lock(dataset.getId());
        // a photo can only be in one dataset
        if (datasetIndexer.existsItem(newItem.getHash())) {
            throw new EntityExistsException(localizedMessage.getText(ITEM_EXISTS_MESSAGE_KEY, newItem.getHash()));
        }
        IndexedItem item = datasetIndexer.addItem(lockedDataset, newItem);
        datasetStorage.addItem(item, inputItem);
        return item;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long addItemTag(Dataset dataset, Long itemId, Tag tag) throws EntityNotFoundException {
        Assert.notNull(tag, localizedMessage.getText(TAG_NULL_MESSAGE_KEY));
        Assert.notNull(tag.getName(), localizedMessage.getText(TAG_NAME_NULL_MESSAGE_KEY));
        Assert.notNull(tag.getValue(), localizedMessage.getText(TAG_VALUE_NULL_MESSAGE_KEY));

        // a photo has each value of a tag only once
        Optional<Tag> existingTag = datasetIndexer.findItemById(dataset, itemId).getTags().stream()
                .filter(t -> t.getName().equals(tag.getName()) && t.getValue().equals(tag.getValue()))
                .findFirst();
        return existingTag.isPresent() ? existingTag.get().getId() : datasetIndexer.addItemTag(dataset, itemId, tag);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Dataset create(Dataset dataset) throws IOException, EntityExistsException {
        checkDatasetName(dataset.getName());
        Dataset createdDataset = datasetIndexer.create(dataset);
        datasetStorage.create(createdDataset);
        return createdDataset;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Dataset dataset) throws IOException {
        Dataset lockedDataset = datasetIndexer.lock(dataset.getId());
        datasetIndexer.delete(lockedDataset);
        datasetStorage.delete(lockedDataset);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteAll() throws IOException {
        datasetIndexer.deleteAll();
        datasetStorage.deleteAll();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteItem(Dataset dataset, Long itemId) throws EntityNotFoundException, IOException {
        Dataset lockedDataset = datasetIndexer.lock(dataset.getId());
        IndexedItem item = datasetIndexer.findItemById(lockedDataset, itemId);
        datasetIndexer.deleteItem(lockedDataset, item);
        datasetStorage.deleteItem(item);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteItemTag(Dataset dataset, Long itemId, Long tagId) throws EntityNotFoundException {
        datasetIndexer.deleteItemTag(dataset, itemId, tagId);
    }

    @Override
    public List<Dataset> findAll() {
        return datasetIndexer.findAll();
    }

    @Override
    public Page<Dataset> findAll(Pageable pageable) {
        return datasetIndexer.findAll(pageable);
    }

    @Override
    public Dataset findById(Long datasetId) throws EntityNotFoundException {
        return datasetIndexer.findById(datasetId);
    }

    @Override
    public Page<IndexedItem> findItems(Dataset dataset, Pageable pageable) {
        return datasetIndexer.findItems(dataset, new SearchCriteriaImpl(), pageable);
    }

    @Override
    public Page<IndexedItem> findItems(Dataset dataset, SearchCriteria searchCriteria, Pageable pageable) {
        return datasetIndexer.findItems(dataset, tagAliasResolver.resolve(searchCriteria), pageable);
    }

    @Override
    public Page<ItemTagInfo> findItemTagsByName(Dataset dataset, String tagName, Pageable pageable) throws EntityNotFoundException {
        return datasetIndexer.findItemTagsByName(dataset, tagAliasResolver.resolve(tagName), pageable);
    }

    @Override
    public Page<String> findDistinctValuesByTagName(Dataset dataset, String tagName, Pageable pageable) throws EntityNotFoundException {
        return datasetIndexer.findDistinctTagValuesByName(dataset, tagAliasResolver.resolve(tagName), pageable);
    }

    @Override
    public Dataset findByName(String datasetName) throws EntityNotFoundException {
        return datasetIndexer.findByName(datasetName);
    }

    @Override
    public IndexedItem findItemById(Dataset dataset, Long itemId) throws EntityNotFoundException {
        return datasetIndexer.findItemById(dataset, itemId);
    }

    @Override
    public IndexedItem findItemByHash(Dataset dataset, String hash) throws EntityNotFoundException {
        return datasetIndexer.findItemByHash(dataset, hash);
    }

    @Override
    public StoredItem getStoredItem(Dataset dataset, IndexedItem item) throws IOException, EntityNotFoundException {
        return datasetStorage.getItem(item);
    }

    @Override
    public StoredItemThumbnail getStoredItemThumbnail(Dataset dataset, IndexedItem item)
            throws IOException, EntityNotFoundException {
        return datasetStorage.getItemThumbnail(item);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reindex(Dataset dataset, Long itemId)
            throws EntityExistsException, EntityNotFoundException, IOException {
        // the file is read with the lock, so that it does not move meanwhile
        Dataset lockedDataset = datasetIndexer.lock(dataset.getId());
        IndexedItem item = new IndexedItemImpl(datasetIndexer.findItemById(lockedDataset, itemId));
        StoredItem storedItem = datasetStorage.getItem(item);
        IndexedItem metadata = itemMetadataReader.read(item.getType(), item.getFilename(), storedItem.getResource());
        IndexedItem updatedItem = datasetIndexer.updateItemMetadata(lockedDataset, itemId, metadata);
        datasetStorage.reindex(updatedItem, item);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Dataset update(Long datasetId, Consumer<Dataset> change) throws IOException {
        Dataset current = datasetIndexer.lock(datasetId);
        // the entity changes later
        String originalDatasetName = current.getName();
        Dataset dataset = new DatasetImpl(originalDatasetName);
        dataset.setId(datasetId);
        dataset.setDescription(current.getDescription());
        change.accept(dataset);
        if (!originalDatasetName.equals(dataset.getName())) {
            checkDatasetName(dataset.getName());
        }
        Dataset updatedDataset = datasetIndexer.update(dataset);
        datasetStorage.update(originalDatasetName, updatedDataset);
        return updatedDataset;
    }

    private void checkDatasetName(String name) {
        if (StringUtils.isBlank(name) || !name.matches(REGEX_DATASET_NAME)) {
            throw new IllegalArgumentException(localizedMessage.getText(DATASET_NAME_NOT_VALID_MESSAGE_KEY));
        }
    }

}
