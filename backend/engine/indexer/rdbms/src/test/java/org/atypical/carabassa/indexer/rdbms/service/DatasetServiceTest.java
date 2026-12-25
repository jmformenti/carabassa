package org.atypical.carabassa.indexer.rdbms.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import java.util.Set;

import org.atypical.carabassa.core.component.tagger.Tagger;
import org.atypical.carabassa.core.configuration.CoreConfiguration;
import org.atypical.carabassa.core.exception.EntityExistsException;
import org.atypical.carabassa.core.exception.EntityNotFoundException;
import org.atypical.carabassa.core.model.Dataset;
import org.atypical.carabassa.core.model.IndexedItem;
import org.atypical.carabassa.core.model.SearchCriteria;
import org.atypical.carabassa.core.model.StoredItem;
import org.atypical.carabassa.core.model.Tag;
import org.atypical.carabassa.core.model.enums.ItemType;
import org.atypical.carabassa.core.model.enums.SearchOperator;
import org.atypical.carabassa.core.model.impl.DatasetImpl;
import org.atypical.carabassa.core.model.impl.SearchConditionImpl;
import org.atypical.carabassa.core.model.impl.SearchCriteriaImpl;
import org.atypical.carabassa.core.model.impl.TagImpl;
import org.atypical.carabassa.core.search.SearchCriteriaParser;
import org.atypical.carabassa.core.service.DatasetService;
import org.atypical.carabassa.indexer.rdbms.configuration.IndexerRdbmsConfiguration;
import org.atypical.carabassa.indexer.rdbms.entity.TagEntity;
import org.atypical.carabassa.indexer.rdbms.entity.TagInfoEntity;
import org.atypical.carabassa.indexer.rdbms.repository.TagInfoRepository;
import org.atypical.carabassa.indexer.rdbms.test.configuration.TestConfiguration;
import org.atypical.carabassa.indexer.rdbms.test.helper.TestHelper;
import org.atypical.carabassa.storage.fs.component.DatasetFSStorage;
import org.atypical.carabassa.storage.fs.configuration.StorageFSConfiguration;
import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;

@ContextConfiguration(classes = { CoreConfiguration.class, IndexerRdbmsConfiguration.class,
        StorageFSConfiguration.class, TestConfiguration.class })
@TestPropertySource("classpath:application.properties")
@DataJpaTest
public class DatasetServiceTest {

    private static final String DATASET_TEST_NAME = "test1";

    @Autowired
    private DatasetService datasetService;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private TagInfoRepository tagInfoRepository;

    @Value("${carabassa.repodir}")
    private String repoDir;

    @BeforeEach
    void setUp() throws EntityExistsException, IOException {
        datasetService.deleteAll();
        datasetService.create(new DatasetImpl(DATASET_TEST_NAME));
        assertTrue(Files.exists(Paths.get(repoDir, DatasetFSStorage.DATASET_DIR, DATASET_TEST_NAME)));
    }

    @AfterEach
    void tearDown() throws IOException {
        datasetService.deleteAll();
    }

    @Test
    void addItemBlankFilename() throws EntityNotFoundException {
        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);

        // WHEN & THEN
        assertThrows(IllegalArgumentException.class,
                () -> datasetService.addItem(dataset, ItemType.IMAGE, null, new ByteArrayResource("test".getBytes())));
    }

    @Test
    void addItemExisting() throws IOException, EntityExistsException, EntityNotFoundException {
        final String FILENAME = "IMG_VALID.jpg";

        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);

        // WHEN
        datasetService.addItem(dataset, ItemType.IMAGE, FILENAME, TestHelper.getImageResource(FILENAME));

        // required to save item in db
        entityManager.flush();

        // THEN
        Dataset finalDataset = datasetService.findByName(DATASET_TEST_NAME);
        assertEquals(1, finalDataset.getItems().size());

        assertThrows(EntityExistsException.class, () -> datasetService.addItem(finalDataset, ItemType.IMAGE, FILENAME,
                TestHelper.getImageResource(FILENAME)));
    }

    @Test
    void addItemInvalid() throws IOException, EntityNotFoundException {
        final String FILENAME = "IMG_INVALID.jpg";

        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);

        Resource resource = TestHelper.getImageResource(FILENAME);

        // WHEN & THEN
        assertThrows(IOException.class, () -> datasetService.addItem(dataset, ItemType.IMAGE, FILENAME, resource));
        assertEquals(0, dataset.getItems().size());
    }

    @Test
    void addItemInvalidTypeFile() throws IOException, EntityExistsException, EntityNotFoundException {
        final String FILENAME = "IMG_INVALID_FILE_TYPE.gif";

        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);

        // WHEN
        IndexedItem indexedItem = datasetService.addItem(dataset, ItemType.IMAGE, FILENAME,
                TestHelper.getImageResource(FILENAME));

        // THEN
        assertNotNull(indexedItem);
        assertEquals("jpg", indexedItem.getFormat());
    }

    @Test
    void addItemNoDateOriginalButWithDateModified() throws IOException, EntityExistsException, EntityNotFoundException {
        final String FILENAME = "IMG_NO_DATE_ORIGINAL.jpg";

        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);

        // WHEN
        IndexedItem indexedItem = datasetService.addItem(dataset, ItemType.IMAGE, FILENAME,
                TestHelper.getImageResource(FILENAME));

        // THEN
        assertNotNull(indexedItem);
        assertNotNull(indexedItem.getCreation());
        assertNull(indexedItem.getModification());
        assertNull(indexedItem.getArchiveTime());
        assertFalse(indexedItem.isArchived());
        assertEquals("jpg", indexedItem.getFormat());
        assertEquals(FILENAME, indexedItem.getFilename());
        assertNotNull(indexedItem.getHash());
        assertEquals("78364f4c8712125fe370f2f9f469122c", indexedItem.getHash());
        assertEquals(43, indexedItem.getTags().size());
    }

    @Test
    void addItemNoDateOriginalButWithDateInFilename()
            throws IOException, EntityExistsException, EntityNotFoundException {
        final String FILENAME = "IMG_20200807_190102.jpg";

        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);

        // WHEN
        IndexedItem indexedItem = datasetService.addItem(dataset, ItemType.IMAGE, FILENAME,
                TestHelper.getImageResource(FILENAME));

        // THEN
        assertNotNull(indexedItem);
        assertNotNull(indexedItem.getCreation());
        assertNull(indexedItem.getModification());
        TestHelper.assertDateInUTC("2020-08-07T19:01:02", indexedItem.getArchiveTimeAsZoned("UTC"));
        assertTrue(indexedItem.isArchived());
        assertEquals("jpg", indexedItem.getFormat());
        assertEquals(FILENAME, indexedItem.getFilename());
        assertNotNull(indexedItem.getHash());
        assertEquals("c90dc72d18cb6c62d8923fc2f276f94f", indexedItem.getHash());
        assertEquals(21, indexedItem.getTags().size());

        // required to save item in db
        entityManager.flush();

        dataset = datasetService.findByName(DATASET_TEST_NAME);

        assertEquals(1, dataset.getItems().size());

        indexedItem = dataset.getItems().iterator().next();

        assertNotNull(indexedItem);
        assertNotNull(indexedItem.getId());
        assertTrue(indexedItem.isArchived());
        assertNotNull(datasetService.findItemById(dataset, indexedItem.getId()));
        StoredItem storedItem = datasetService.getStoredItem(dataset, indexedItem);
        assertNotNull(storedItem);
        assertEquals(FILENAME, storedItem.getStoredItemInfo().getOriginalFilename());
    }

    @Test
    void addItemNotArchived() throws IOException, EntityExistsException, EntityNotFoundException {
        final String FILENAME = "IMG_NO_DATE.jpg";

        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);

        // WHEN
        IndexedItem indexedItem = datasetService.addItem(dataset, ItemType.IMAGE, FILENAME,
                TestHelper.getImageResource(FILENAME));

        // THEN
        assertNotNull(indexedItem);
        assertNotNull(indexedItem.getCreation());
        assertNull(indexedItem.getModification());
        assertNull(indexedItem.getArchiveTime());
        assertFalse(indexedItem.isArchived());
        assertEquals("jpg", indexedItem.getFormat());
        assertEquals(FILENAME, indexedItem.getFilename());
        assertNotNull(indexedItem.getHash());
        assertEquals("c90dc72d18cb6c62d8923fc2f276f94f", indexedItem.getHash());
        assertEquals(21, indexedItem.getTags().size());

        // required to save item in db
        entityManager.flush();

        dataset = datasetService.findByName(DATASET_TEST_NAME);

        assertEquals(1, dataset.getItems().size());

        indexedItem = dataset.getItems().iterator().next();

        assertNotNull(indexedItem);
        assertNotNull(indexedItem.getId());
        assertFalse(indexedItem.isArchived());
        assertNotNull(datasetService.findItemById(dataset, indexedItem.getId()));
        StoredItem storedItem = datasetService.getStoredItem(dataset, indexedItem);
        assertNotNull(storedItem);
        assertEquals(FILENAME, storedItem.getStoredItemInfo().getOriginalFilename());
    }

    @Test
    void addItemNullContent() throws EntityNotFoundException {
        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);

        // WHEN & THEN
        assertThrows(IllegalArgumentException.class,
                () -> datasetService.addItem(dataset, ItemType.IMAGE, "test", null));
    }

    @Test
    void addItemTagInvalid() throws EntityNotFoundException, IOException, EntityExistsException {
        final String FILENAME = "IMG_VALID.jpg";
        final String TAG_VALUE = "test";

        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);

        // WHEN
        datasetService.addItem(dataset, ItemType.IMAGE, FILENAME, TestHelper.getImageResource(FILENAME));

        // required to save item in db
        entityManager.flush();

        // THEN
        final Dataset finalDataset = datasetService.findByName(DATASET_TEST_NAME);
        assertEquals(1, finalDataset.getItems().size());
        IndexedItem indexedItem = finalDataset.getItems().iterator().next();

        assertThrows(IllegalArgumentException.class,
                () -> datasetService.addItemTag(finalDataset, indexedItem.getId(), null));

        Tag tag = new TagEntity(new TagImpl(null, TAG_VALUE));

        assertThrows(IllegalArgumentException.class,
                () -> datasetService.addItemTag(finalDataset, indexedItem.getId(), tag));

        Tag tagWithNullValue = new TagImpl("meta.newTag", null);

        assertThrows(IllegalArgumentException.class,
                () -> datasetService.addItemTag(finalDataset, indexedItem.getId(), tagWithNullValue));
    }

    @Test
    void addItemTagOK() throws EntityNotFoundException, IOException, EntityExistsException {
        final String FILENAME = "IMG_VALID.jpg";
        final String TAG_NAME = "meta.newTag";
        final String TAG_VALUE = "test";

        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);

        // WHEN
        datasetService.addItem(dataset, ItemType.IMAGE, FILENAME, TestHelper.getImageResource(FILENAME));

        // required to save item in db
        entityManager.flush();

        // THEN
        dataset = datasetService.findByName(DATASET_TEST_NAME);
        assertEquals(1, dataset.getItems().size());
        IndexedItem indexedItem = dataset.getItems().iterator().next();

        Tag tag = new TagEntity(new TagImpl(TAG_NAME, TAG_VALUE));
        Long tagId = datasetService.addItemTag(dataset, indexedItem.getId(), tag);
        assertNotNull(tagId);

        // required to save item in db
        entityManager.flush();

        dataset = datasetService.findByName(DATASET_TEST_NAME);
        assertEquals(1, dataset.getItems().size());

        indexedItem = dataset.getItems().iterator().next();
        Set<Tag> tags = indexedItem.getTags(TAG_NAME);
        assertNotNull(tags);
        assertEquals(1, tags.size());

        tag = tags.iterator().next();
        assertEquals(TAG_VALUE, tag.getValue(String.class));
    }

    @Test
    void addItemTagDuplicate() throws EntityNotFoundException, IOException, EntityExistsException {
        final String FILENAME = "IMG_VALID.jpg";
        final String TAG_NAME = "meta.newTag";
        final String TAG_VALUE = "test";

        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);

        datasetService.addItem(dataset, ItemType.IMAGE, FILENAME, TestHelper.getImageResource(FILENAME));

        // required to save item in db
        entityManager.flush();

        dataset = datasetService.findByName(DATASET_TEST_NAME);
        assertEquals(1, dataset.getItems().size());
        IndexedItem indexedItem = dataset.getItems().iterator().next();

        Tag tag = new TagEntity(new TagImpl(TAG_NAME, TAG_VALUE));
        Long firstTagId = datasetService.addItemTag(dataset, indexedItem.getId(), tag);
        assertNotNull(firstTagId);

        // required to save tag in db
        entityManager.flush();

        dataset = datasetService.findByName(DATASET_TEST_NAME);
        indexedItem = dataset.getItems().iterator().next();
        int tagsAfterFirst = indexedItem.getTags().size();

        // WHEN – add the exact same tag again
        Long secondTagId = datasetService.addItemTag(dataset, indexedItem.getId(), tag);

        // THEN – must return the same ID and must not create a duplicate
        assertEquals(firstTagId, secondTagId);

        entityManager.flush();
        dataset = datasetService.findByName(DATASET_TEST_NAME);
        indexedItem = dataset.getItems().iterator().next();
        assertEquals(tagsAfterFirst, indexedItem.getTags().size());
    }

    @Test
    void addItemValid() throws IOException, EntityExistsException, EntityNotFoundException {
        final String FILENAME = "IMG_VALID.jpg";

        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);

        // WHEN
        IndexedItem indexedItem = datasetService.addItem(dataset, ItemType.IMAGE, FILENAME,
                TestHelper.getImageResource(FILENAME));

        // THEN
        assertNotNull(indexedItem);
        assertEquals(ItemType.IMAGE, indexedItem.getType());
        assertNotNull(indexedItem.getCreation());
        assertNull(indexedItem.getModification());
        TestHelper.assertDateInUTC("2005-01-17T15:20:40", indexedItem.getArchiveTimeAsZoned("UTC"));
        assertTrue(indexedItem.isArchived());
        assertEquals("jpg", indexedItem.getFormat());
        assertEquals(FILENAME, indexedItem.getFilename());
        assertNotNull(indexedItem.getHash());
        assertEquals("f127c350588b861e813c45118b74aaec", indexedItem.getHash());
        assertEquals(1057657, indexedItem.getSize());
        assertEquals(86, indexedItem.getTags().size());

        // required to save item in db
        entityManager.flush();

        dataset = datasetService.findByName(DATASET_TEST_NAME);
        assertEquals(1, dataset.getItems().size());

        indexedItem = datasetService.findItemById(dataset, indexedItem.getId());
        assertNotNull(indexedItem);
        assertNotNull(indexedItem.getId());
        TestHelper.assertDateInUTC("2005-01-17T15:20:40", indexedItem.getArchiveTimeAsZoned("UTC"));

        StoredItem storedItem = datasetService.getStoredItem(dataset, indexedItem);
        assertNotNull(storedItem);
        assertEquals(FILENAME, storedItem.getStoredItemInfo().getOriginalFilename());
    }

    @Test
    void addItemVideo() throws IOException, EntityExistsException, EntityNotFoundException {
        final String FILENAME = "VID_20200807_190102.mp4";

        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);

        // WHEN
        IndexedItem indexedItem = datasetService.addItem(dataset, ItemType.VIDEO, FILENAME,
                TestHelper.getVideoResource(FILENAME));

        // THEN
        assertNotNull(indexedItem);
        assertEquals(ItemType.VIDEO, indexedItem.getType());
        assertNotNull(indexedItem.getCreation());
        assertNull(indexedItem.getModification());
        TestHelper.assertDateInUTC("2020-08-07T17:01:06", indexedItem.getArchiveTimeAsZoned("UTC"));
        assertTrue(indexedItem.isArchived());
        assertEquals("mp4", indexedItem.getFormat());
        assertEquals(FILENAME, indexedItem.getFilename());
        assertNotNull(indexedItem.getHash());
        assertEquals("6206f0e6d42d699a285d5dc273d7d5a3", indexedItem.getHash());
        assertEquals(784144, indexedItem.getSize());
        assertEquals(35, indexedItem.getTags().size());

        // required to save item in db
        entityManager.flush();

        dataset = datasetService.findByName(DATASET_TEST_NAME);
        assertEquals(1, dataset.getItems().size());

        indexedItem = datasetService.findItemById(dataset, indexedItem.getId());
        assertNotNull(indexedItem);
        assertNotNull(indexedItem.getId());
        TestHelper.assertDateInUTC("2020-08-07T17:01:06", indexedItem.getArchiveTimeAsZoned("UTC"));

        StoredItem storedItem = datasetService.getStoredItem(dataset, indexedItem);
        assertNotNull(storedItem);
        assertEquals(FILENAME, storedItem.getStoredItemInfo().getOriginalFilename());
    }

    @Test
    void createInvalidName() throws EntityExistsException, IOException {
        assertThrows(IllegalArgumentException.class, () -> datasetService.create(new DatasetImpl("Hi ")));

        assertThrows(IllegalArgumentException.class, () -> datasetService.create(new DatasetImpl("tmp/h")));

        assertNotNull(datasetService.create(new DatasetImpl("2020-01-11_Test")));
    }

    @Test
    void delete() throws IOException, EntityNotFoundException {
        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);
        assertNotNull(dataset);

        // WHEN
        datasetService.delete(dataset);

        // THEN
        assertThrows(EntityNotFoundException.class, () -> datasetService.findByName(DATASET_TEST_NAME));
    }

    @Test
    void deleteItemArchived() throws IOException, EntityExistsException, EntityNotFoundException {
        final String FILENAME = "IMG_VALID.jpg";
        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);

        datasetService.addItem(dataset, ItemType.IMAGE, FILENAME, TestHelper.getImageResource(FILENAME));

        // required to save item in db
        entityManager.flush();

        dataset = datasetService.findByName(DATASET_TEST_NAME);
        assertEquals(1, dataset.getItems().size());

        final IndexedItem indexedItem = dataset.getItems().iterator().next();
        assertNotNull(indexedItem);
        Long itemId = indexedItem.getId();
        assertNotNull(itemId);

        // WHEN
        datasetService.deleteItem(dataset, itemId);

        // required to delete item in db
        entityManager.flush();

        // THEN
        final Dataset finalDataset = datasetService.findByName(DATASET_TEST_NAME);
        assertEquals(0, finalDataset.getItems().size());

        assertThrows(EntityNotFoundException.class, () -> datasetService.findItemById(finalDataset, itemId));
        assertThrows(EntityNotFoundException.class, () -> datasetService.getStoredItem(finalDataset, indexedItem));

        // verify trash
        assertTrue(Files.exists(Paths.get(repoDir, DatasetFSStorage.TRASH_DIR, DATASET_TEST_NAME, indexedItem.getHash() + ".jpg")), "Main file should be in trash");
        assertTrue(Files.exists(Paths.get(repoDir, DatasetFSStorage.TRASH_DIR, DATASET_TEST_NAME, indexedItem.getHash() + ".json")), "JSON file should be in trash");
        assertTrue(Files.exists(Paths.get(repoDir, DatasetFSStorage.TRASH_DIR, DATASET_TEST_NAME, "." + indexedItem.getHash() + "_thumb.jpg")), "Thumbnail file should be in trash");
    }

    @Test
    void deleteItemNotArchived() throws IOException, EntityExistsException, EntityNotFoundException {
        final String FILENAME = "IMG_NO_DATE.jpg";

        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);

        datasetService.addItem(dataset, ItemType.IMAGE, FILENAME, TestHelper.getImageResource(FILENAME));

        // required to save item in db
        entityManager.flush();

        dataset = datasetService.findByName(DATASET_TEST_NAME);
        assertEquals(1, dataset.getItems().size());

        final IndexedItem finalIndexedItem = dataset.getItems().iterator().next();
        assertNotNull(finalIndexedItem);
        Long itemId = finalIndexedItem.getId();
        assertNotNull(itemId);

        // WHEN
        datasetService.deleteItem(dataset, itemId);

        // required to delete item in db
        entityManager.flush();

        // THEN
        final Dataset finalDataset = datasetService.findByName(DATASET_TEST_NAME);
        assertEquals(0, finalDataset.getItems().size());

        assertThrows(EntityNotFoundException.class, () -> datasetService.findItemById(finalDataset, itemId));
        assertThrows(EntityNotFoundException.class, () -> datasetService.getStoredItem(finalDataset, finalIndexedItem));

        // verify trash
        assertTrue(Files.exists(Paths.get(repoDir, DatasetFSStorage.TRASH_DIR, DATASET_TEST_NAME, finalIndexedItem.getHash() + ".jpg")), "Main file should be in trash");
        assertTrue(Files.exists(Paths.get(repoDir, DatasetFSStorage.TRASH_DIR, DATASET_TEST_NAME, finalIndexedItem.getHash() + ".json")), "JSON file should be in trash");
        assertTrue(Files.exists(Paths.get(repoDir, DatasetFSStorage.TRASH_DIR, DATASET_TEST_NAME, "." + finalIndexedItem.getHash() + "_thumb.jpg")), "Thumbnail file should be in trash");
    }

    @Test
    void deleteItemTag() throws IOException, EntityExistsException, EntityNotFoundException {
        final String FILENAME = "IMG_VALID.jpg";
        final String TAG_NAME = "meta.ExposureIndex";
        final String TAG_VALUE = "140/1";

        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);

        datasetService.addItem(dataset, ItemType.IMAGE, FILENAME, TestHelper.getImageResource(FILENAME));

        // required to save item in db
        entityManager.flush();

        dataset = datasetService.findByName(DATASET_TEST_NAME);
        assertEquals(1, dataset.getItems().size());

        IndexedItem indexedItem = dataset.getItems().iterator().next();
        Set<Tag> tags = indexedItem.getTags(TAG_NAME);
        assertNotNull(tags);
        assertEquals(1, tags.size());

        Tag tag = tags.iterator().next();
        assertEquals(TAG_VALUE, tag.getValue(String.class));

        // WHEN
        datasetService.deleteItemTag(dataset, indexedItem.getId(), tag.getId());

        // required to save item in db
        entityManager.flush();

        // THEN
        tags = indexedItem.getTags(TAG_NAME);
        assertNotNull(tags);
        assertEquals(0, tags.size());
    }

    @Test
    void deleteItemTagNotFound() throws EntityNotFoundException, IOException, EntityExistsException {
        final String FILENAME = "IMG_VALID.jpg";

        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);

        datasetService.addItem(dataset, ItemType.IMAGE, FILENAME, TestHelper.getImageResource(FILENAME));

        // required to save item in db
        entityManager.flush();

        Dataset finalDataset = datasetService.findByName(DATASET_TEST_NAME);
        assertEquals(1, finalDataset.getItems().size());
        IndexedItem indexedItem = finalDataset.getItems().iterator().next();

        // WHEN & THEN
        assertThrows(EntityNotFoundException.class,
                () -> datasetService.deleteItemTag(finalDataset, indexedItem.getId(), -1L));
    }

    @Test
    void findAll() {
        // WHEN
        List<Dataset> datasets = datasetService.findAll();

        // THEN
        assertNotNull(datasets);
        assertEquals(1, datasets.size());
    }

    @Test
    void findById() throws EntityNotFoundException {
        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);
        assertNotNull(dataset);

        // WHEN
        dataset = datasetService.findById(dataset.getId());

        // THEN
        assertNotNull(dataset);
    }

    @Test
    void findByItemTagId() throws EntityNotFoundException, IOException, EntityExistsException {
        final String FILENAME = "IMG_NO_DATE.jpg";

        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);

        IndexedItem indexedItem = datasetService.addItem(dataset, ItemType.IMAGE, FILENAME,
                TestHelper.getImageResource(FILENAME));

        assertNotNull(indexedItem);
        Tag hashTag = indexedItem.getFirstTag(Tagger.TAG_HASH);
        assertNotNull(hashTag);

        Long tagId = hashTag.getId();
        String hash = (String) hashTag.getValue();

        // required to save item in db
        entityManager.flush();

        dataset = datasetService.findByName(DATASET_TEST_NAME);

        assertEquals(1, dataset.getItems().size());

        indexedItem = dataset.getItems().iterator().next();

        assertNotNull(indexedItem);
        assertNotNull(indexedItem.getId());

        // WHEN
        Tag persistedHashTag = datasetService.findItemTagById(dataset, indexedItem.getId(), tagId);

        // THEN
        assertNotNull(persistedHashTag);
        assertEquals(hash, persistedHashTag.getValue());
    }

    @Test
    void findItems() throws EntityNotFoundException, IOException, EntityExistsException {
        final String FILENAME1 = "IMG_VALID.jpg";
        final String FILENAME2 = "IMG_NO_DATE.jpg";

        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);
        datasetService.addItem(dataset, ItemType.IMAGE, FILENAME1, TestHelper.getImageResource(FILENAME1));
        datasetService.addItem(dataset, ItemType.IMAGE, FILENAME2, TestHelper.getImageResource(FILENAME2));

        // required to save item in db
        entityManager.flush();

        // WHEN
        Page<IndexedItem> indexedItems = datasetService.findItems(dataset, PageRequest.of(0, 10));

        // THEN
        assertNotNull(indexedItems);
        assertEquals(2, indexedItems.getNumberOfElements());
        assertEquals(2, indexedItems.getTotalElements());

        // WHEN
        indexedItems = datasetService.findItems(dataset, PageRequest.of(0, 1, Sort.by("hash").ascending()));

        // THEN
        assertNotNull(indexedItems);
        assertEquals(1, indexedItems.getNumberOfElements());
        assertEquals("c90dc72d18cb6c62d8923fc2f276f94f", indexedItems.getContent().get(0).getHash());
        assertEquals(2, indexedItems.getTotalElements());

        indexedItems = datasetService.findItems(dataset, PageRequest.of(1, 1, Sort.by("id").ascending()));
        assertNotNull(indexedItems);
        assertEquals(1, indexedItems.getNumberOfElements());
        assertEquals("c90dc72d18cb6c62d8923fc2f276f94f", indexedItems.getContent().get(0).getHash());
        assertEquals(2, indexedItems.getTotalElements());
    }

    @Test
    void findItemsSearch() throws EntityNotFoundException, IOException, EntityExistsException {
        final String FILENAME1 = "IMG_VALID.jpg";
        final String FILENAME2 = "IMG_NO_DATE.jpg";

        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);
        datasetService.addItem(dataset, ItemType.IMAGE, FILENAME1, TestHelper.getImageResource(FILENAME1));
        datasetService.addItem(dataset, ItemType.IMAGE, FILENAME2, TestHelper.getImageResource(FILENAME2));

        // required to save item in db
        entityManager.flush();

        // WHEN
        SearchCriteria searchCriteria = new SearchCriteriaImpl(
                new SearchConditionImpl("meta.YearCreated", SearchOperator.EQUAL, "2005"));
        Page<IndexedItem> indexedItems = datasetService.findItems(dataset, searchCriteria, PageRequest.of(0, 10));

        // THEN
        assertNotNull(indexedItems);
        assertEquals(1, indexedItems.getNumberOfElements());
        assertEquals(1, indexedItems.getTotalElements());
    }

    @Test
    void findItemsSearchParsedTagNameWithCapitals() throws EntityNotFoundException, IOException, EntityExistsException {
        final String FILENAME1 = "IMG_VALID.jpg";
        final String FILENAME2 = "IMG_NO_DATE.jpg";

        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);
        datasetService.addItem(dataset, ItemType.IMAGE, FILENAME1, TestHelper.getImageResource(FILENAME1));
        datasetService.addItem(dataset, ItemType.IMAGE, FILENAME2, TestHelper.getImageResource(FILENAME2));

        // required to save item in db
        entityManager.flush();

        // WHEN
        SearchCriteria searchCriteria = SearchCriteriaParser.parse("meta.YearCreated:2005");
        Page<IndexedItem> indexedItems = datasetService.findItems(dataset, searchCriteria, PageRequest.of(0, 10));

        // THEN
        assertNotNull(indexedItems);
        assertEquals(1, indexedItems.getTotalElements());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            // search | expected item: 1, 2 or none
            "META.yearcreated:2005 | 1",
            "race:sprint | 1",
            "Race:sprint | 1",
            "\"Race Name\":sprint | 1",
            "\"race name\":sprint | 1",
            "missing_tag:race | 2",
            "missing_tag:Race | 2",
            "missing_tag:\"race name\" | 2",
            "km:10.567 | 1",
            "alt:1234.5 | 1",
            "half:10.5 | 1",
            "10.567 | 1",
            "n:1234 | 1",
            "km>10 | 1",
            "km:10.56 | ",
            "km:10.567d | " })
    void findItemsSearchParsed(String search, Integer expectedItem)
            throws EntityNotFoundException, IOException, EntityExistsException {
        final String FILENAME1 = "IMG_VALID.jpg";
        final String FILENAME2 = "IMG_NO_DATE.jpg";

        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);
        IndexedItem item1 = datasetService.addItem(dataset, ItemType.IMAGE, FILENAME1,
                TestHelper.getImageResource(FILENAME1));
        IndexedItem item2 = datasetService.addItem(dataset, ItemType.IMAGE, FILENAME2,
                TestHelper.getImageResource(FILENAME2));

        datasetService.addItemTag(dataset, item1.getId(), new TagEntity(new TagImpl("Race", "sprint")));
        datasetService.addItemTag(dataset, item1.getId(), new TagEntity(new TagImpl("km", 10.567d)));
        datasetService.addItemTag(dataset, item1.getId(), new TagEntity(new TagImpl("alt", 1234.5d)));
        datasetService.addItemTag(dataset, item1.getId(), new TagEntity(new TagImpl("half", 10.5d)));
        datasetService.addItemTag(dataset, item1.getId(), new TagEntity(new TagImpl("n", 1234L)));

        TagInfoEntity tagInfo = new TagInfoEntity();
        tagInfo.setTagName("Race");
        tagInfo.setAlias("Race Name");
        tagInfoRepository.save(tagInfo);

        // required to save item in db
        entityManager.flush();

        // WHEN
        Page<IndexedItem> indexedItems = datasetService.findItems(dataset, SearchCriteriaParser.parse(search),
                PageRequest.of(0, 10));

        // THEN
        assertNotNull(indexedItems);
        if (expectedItem == null) {
            assertEquals(0, indexedItems.getTotalElements());
        } else {
            assertEquals(1, indexedItems.getTotalElements());
            IndexedItem expected = expectedItem == 1 ? item1 : item2;
            assertEquals(expected.getId(), indexedItems.getContent().get(0).getId());
        }
    }

    @Test
    void findItemsSearchWithSort() throws EntityNotFoundException, IOException, EntityExistsException {
        final String FILENAME1 = "IMG_VALID.jpg";
        final String FILENAME2 = "IMG_NO_DATE.jpg";

        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);
        IndexedItem item1 = datasetService.addItem(dataset, ItemType.IMAGE, FILENAME1, TestHelper.getImageResource(FILENAME1));
        IndexedItem item2 = datasetService.addItem(dataset, ItemType.IMAGE, FILENAME2, TestHelper.getImageResource(FILENAME2));

        datasetService.addItemTag(dataset, item1.getId(), new TagEntity(new TagImpl("duplicated", "true")));
        datasetService.addItemTag(dataset, item1.getId(), new TagEntity(new TagImpl("duplicated.group", "group1")));
        datasetService.addItemTag(dataset, item2.getId(), new TagEntity(new TagImpl("duplicated", "false")));

        // required to save item in db
        entityManager.flush();

        // WHEN
        SearchCriteria searchCriteria = new SearchCriteriaImpl(
                new SearchConditionImpl("duplicated", SearchOperator.EQUAL, "true"));
        Page<IndexedItem> indexedItems = datasetService.findItems(dataset, searchCriteria,
                PageRequest.of(0, 10, Sort.by("duplicated.group").ascending()));

        // THEN
        assertNotNull(indexedItems);
        assertEquals(1, indexedItems.getTotalElements());
    }

    @Test
    void findByName() throws EntityNotFoundException {
        assertNotNull(datasetService.findByName(DATASET_TEST_NAME));
    }

    @Test
    void update() throws EntityNotFoundException, IOException {
        final String DESC = "new description!";

        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);
        assertNotNull(dataset.getCreation());
        assertNull(dataset.getModification());
        assertNull(dataset.getDescription());
        dataset.setDescription(DESC);

        // WHEN
        Dataset updatedDataset = datasetService.update(DATASET_TEST_NAME, dataset);

        // required to execute @PreUpdate on Dataset
        entityManager.flush();

        // THEN
        assertNotNull(updatedDataset.getCreation());
        assertNotNull(updatedDataset.getModification());
        assertNotNull(updatedDataset.getDescription());
        assertEquals(DESC, updatedDataset.getDescription());
    }

    @Test
    void reindex() throws IOException, EntityExistsException, EntityNotFoundException {
        final String FILENAME = "IMG_VALID.jpg";
        final String TAG_NAME = "meta.newTag";
        final String TAG_VALUE = "test";

        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);
        IndexedItem indexedItem = datasetService.addItem(dataset, ItemType.IMAGE, FILENAME,
                TestHelper.getImageResource(FILENAME));

        dataset = datasetService.findByName(DATASET_TEST_NAME);
        assertNotNull(datasetService.addItemTag(dataset, indexedItem.getId(),
                new TagEntity(new TagImpl(TAG_NAME, TAG_VALUE))));

        assertEquals(1, dataset.getItems().size());
        indexedItem = dataset.getItems().iterator().next();

        Set<Tag> tags = indexedItem.getTags();
        assertNotNull(tags);
        assertEquals(87, tags.size());

        // WHEN
        datasetService.reindex(dataset, indexedItem.getId());

        // THEN
        tags = indexedItem.getTags();
        assertNotNull(tags);
        assertEquals(86, tags.size());
    }

    @Test
    void updateChangeName() throws EntityNotFoundException, IOException {
        // GIVEN
        final String DATASET_TEST_NEW_NAME = "othername";
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);

        // WHEN
        dataset.setName(DATASET_TEST_NEW_NAME);
        datasetService.update(DATASET_TEST_NAME, dataset);

        // THEN
        assertNotNull(datasetService.findByName(DATASET_TEST_NEW_NAME));
    }

}
