package org.atypical.carabassa.indexer.rdbms.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.atypical.carabassa.core.component.indexer.DatasetIndexer;
import org.atypical.carabassa.core.component.tagger.Tagger;
import org.atypical.carabassa.core.configuration.CoreConfiguration;
import org.atypical.carabassa.core.exception.EntityExistsException;
import org.atypical.carabassa.core.exception.EntityNotFoundException;
import org.atypical.carabassa.core.model.BoundingBox;
import org.atypical.carabassa.core.model.Dataset;
import org.atypical.carabassa.core.model.IndexedItem;
import org.atypical.carabassa.core.model.SearchCriteria;
import org.atypical.carabassa.core.model.StoredItem;
import org.atypical.carabassa.core.model.Tag;
import org.atypical.carabassa.core.model.TagInfo;
import org.atypical.carabassa.core.model.enums.ItemType;
import org.atypical.carabassa.core.model.enums.SearchOperator;
import org.atypical.carabassa.core.model.enums.ValueType;
import org.atypical.carabassa.core.model.impl.BoundingBoxImpl;
import org.atypical.carabassa.core.model.impl.DatasetImpl;
import org.atypical.carabassa.core.model.impl.SearchConditionImpl;
import org.atypical.carabassa.core.model.impl.SearchCriteriaImpl;
import org.atypical.carabassa.core.model.impl.TagImpl;
import org.atypical.carabassa.core.model.impl.TagInfoImpl;
import org.atypical.carabassa.core.search.SearchCriteriaParser;
import org.atypical.carabassa.core.service.DatasetService;
import org.atypical.carabassa.core.service.TagInfoService;
import org.atypical.carabassa.indexer.rdbms.configuration.IndexerRdbmsConfiguration;
import org.atypical.carabassa.indexer.rdbms.entity.DatasetEntity;
import org.atypical.carabassa.indexer.rdbms.entity.IndexedItemEntity;
import org.atypical.carabassa.indexer.rdbms.test.configuration.TestConfiguration;
import org.atypical.carabassa.indexer.rdbms.test.helper.TestHelper;
import org.atypical.carabassa.storage.fs.component.DatasetFSStorage;
import org.atypical.carabassa.storage.fs.configuration.StorageFSConfiguration;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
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
import org.springframework.core.NestedExceptionUtils;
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
    private TagInfoService tagInfoService;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private DatasetIndexer datasetIndexer;

    @Value("${carabassa.repodir}")
    private String repoDir;

    @Value("${carabassa.default-tz}")
    private String defaultTimeZone;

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
        assertThrows(IllegalArgumentException.class,
                () -> datasetService.addItem(dataset, ItemType.IMAGE, FILENAME, resource));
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
        // the name has the local time of the phone, as the date that the camera writes
        TestHelper.assertDateInUTC("2020-08-07T17:01:02", indexedItem.getArchiveTimeAsZoned("UTC"));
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
    void addItemNullType() throws EntityNotFoundException, IOException {
        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);
        Resource resource = TestHelper.getImageResource("IMG_VALID.jpg");

        // WHEN & THEN
        assertThrows(IllegalArgumentException.class,
                () -> datasetService.addItem(dataset, null, "IMG_VALID.jpg", resource));
    }

    @Test
    void addItemInvalidDateInFilename() throws IOException, EntityExistsException, EntityNotFoundException {
        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);

        // WHEN: the name has the form of a date, but the month 13 does not exist
        IndexedItem indexedItem = datasetService.addItem(dataset, ItemType.IMAGE, "IMG_20201307_190102.jpg",
                TestHelper.getImageResource("IMG_20200807_190102.jpg"));

        // THEN
        assertNull(indexedItem.getArchiveTime());
        assertFalse(indexedItem.isArchived());
    }

    @Test
    void addItemExistingInAnotherDataset() throws IOException, EntityExistsException, EntityNotFoundException {
        // GIVEN
        addItems(datasetService.findByName(DATASET_TEST_NAME), 1);
        Dataset anotherDataset = datasetService.create(new DatasetImpl("another"));

        // WHEN & THEN
        assertThrows(EntityExistsException.class, () -> addItems(anotherDataset, 1));
        assertEquals(0, datasetService.findItems(anotherDataset, PageRequest.of(0, 10)).getTotalElements());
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

        Tag tag = new TagImpl(null, TAG_VALUE);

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

        Tag tag = new TagImpl(TAG_NAME, TAG_VALUE);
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

        Tag tag = new TagImpl(TAG_NAME, TAG_VALUE);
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
        // the thumbnail is made when it is asked for
        assertNotNull(datasetService.getStoredItemThumbnail(dataset, indexedItem));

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
        // the thumbnail is made when it is asked for
        assertNotNull(datasetService.getStoredItemThumbnail(dataset, finalIndexedItem));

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
        Tag persistedHashTag = findTag(dataset, indexedItem.getId(), tagId);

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

        datasetService.addItemTag(dataset, item1.getId(), new TagImpl("Race", "sprint"));
        datasetService.addItemTag(dataset, item1.getId(), new TagImpl("km", 10.567d));
        datasetService.addItemTag(dataset, item1.getId(), new TagImpl("alt", 1234.5d));
        datasetService.addItemTag(dataset, item1.getId(), new TagImpl("half", 10.5d));
        datasetService.addItemTag(dataset, item1.getId(), new TagImpl("n", 1234L));

        TagInfo tagInfo = new TagInfoImpl();
        tagInfo.setTagName("Race");
        tagInfo.setAlias("Race Name");
        tagInfo.setType(ValueType.STRING);
        tagInfoService.create(tagInfo);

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

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            // search | expected items: 1 has the tag of "Stars", 2 the one of "stars" and 3 the one of "type"
            // the parser writes the name before the operator in lower case, but not the one of missing_tag
            "stars:5 | 2",
            "Stars:5 | 2",
            "missing_tag:Stars | 2 3",
            "missing_tag:stars | 1 3",
            "missing_tag:STARS | 2 3",
            "missing_tag:type | 1 2",
            "type:I | 1 2 3",
            "type:5 | " })
    void findItemsSearchAlias(String search, String expectedItems)
            throws EntityNotFoundException, IOException, EntityExistsException {
        // GIVEN: two aliases that only differ in the case, and another one that is a reserved word of the search
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);
        List<Long> ids = addItems(dataset, 3);
        addTagWithAlias(dataset, ids.get(0), "rating", "Stars");
        addTagWithAlias(dataset, ids.get(1), "score", "stars");
        addTagWithAlias(dataset, ids.get(2), "kind", "type");
        entityManager.flush();

        // WHEN
        Page<IndexedItem> indexedItems = datasetService.findItems(dataset, SearchCriteriaParser.parse(search),
                PageRequest.of(0, 10, Sort.by("id")));

        // THEN
        assertEquals(expectedItems == null ? "" : expectedItems, indexedItems.getContent().stream()
                .map(item -> String.valueOf(ids.indexOf(item.getId()) + 1)).collect(Collectors.joining(" ")));
    }

    @ParameterizedTest
    @CsvSource({
            // name or alias, number of items with that tag: unlike in a search, the case has to be the same
            "rating, 1",
            "Stars, 1",
            "STARS, 0" })
    void findTagsAndValuesByAlias(String name, int expectedItems)
            throws EntityNotFoundException, IOException, EntityExistsException {
        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);
        addTagWithAlias(dataset, addItems(dataset, 1).get(0), "rating", "Stars");
        entityManager.flush();

        // WHEN & THEN
        assertEquals(expectedItems,
                datasetService.findItemTagsByName(dataset, name, PageRequest.of(0, 10)).getTotalElements());
        assertEquals(expectedItems,
                datasetService.findDistinctValuesByTagName(dataset, name, PageRequest.of(0, 10)).getTotalElements());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            // search | expected items: 1 has a 3, 2 a 3.5, 3 a 4 and 4 a 3.0
            "rating:3 | 1 4",
            "rating:3.0 | 1 4",
            "rating:3.50 | 2",
            "rating>=3.5 | 2 3",
            "rating>3 | 2 3",
            "rating<3.5 | 1 4",
            "rating<=3.5 | 1 2 4",
            "rating<1e400 | 1 2 3 4",
            "big:9007199254740993 | 1",
            "big>9007199254740992 | 1",
            "big<9007199254740993 | 2" })
    void findItemsSearchNumbers(String search, String expectedItems)
            throws EntityNotFoundException, IOException, EntityExistsException {
        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);
        List<Long> ids = addItems(dataset, 4);
        addTag(dataset, ids.get(0), "rating", 3L);
        addTag(dataset, ids.get(1), "rating", 3.5d);
        addTag(dataset, ids.get(2), "rating", 4L);
        addTag(dataset, ids.get(3), "rating", 3.0d);
        // the same number once they are decimals
        addTag(dataset, ids.get(0), "big", 9007199254740993L);
        addTag(dataset, ids.get(1), "big", 9007199254740992L);
        entityManager.flush();

        // WHEN
        Page<IndexedItem> indexedItems = datasetService.findItems(dataset, SearchCriteriaParser.parse(search),
                PageRequest.of(0, 10, Sort.by("id")));

        // THEN
        assertEquals(expectedItems, indexedItems.getContent().stream()
                .map(item -> String.valueOf(ids.indexOf(item.getId()) + 1)).collect(Collectors.joining(" ")));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            // search | expected items, which are in the order of DATES
            "on:2020-08-14 | 1",
            "on:2020-08-15 | 2 3",
            "on:2020-08-16 | ",
            "from:2020-08-15 | 2 3 4 5",
            "to:2020-08-14 | 1",
            "from:2020-08-15 to:2020-12-30 | 2 3",
            "on:2020-12 | 4",
            "on:2021-01 | 5",
            "on:2020 | 1 2 3 4",
            "from:2021 | 5",
            "to:2020 | 1 2 3 4" })
    void findItemsSearchDays(String search, String expectedItems)
            throws EntityNotFoundException, IOException, EntityExistsException {
        // GIVEN: photos near midnight, where the day is another one in UTC
        final List<String> DATES = List.of("2020-08-14T23:30", "2020-08-15T00:30", "2020-08-15T23:30",
                "2020-12-31T23:30", "2021-01-01T00:30");
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);
        List<Long> ids = addItems(dataset, DATES.size());
        for (int i = 0; i < DATES.size(); i++) {
            entityManager.find(IndexedItemEntity.class, ids.get(i))
                    .setArchiveTime(LocalDateTime.parse(DATES.get(i)).atZone(ZoneId.of(defaultTimeZone)).toInstant());
        }
        entityManager.flush();

        // WHEN
        Page<IndexedItem> indexedItems = datasetService.findItems(dataset, SearchCriteriaParser.parse(search),
                PageRequest.of(0, 10, Sort.by("id")));

        // THEN
        assertEquals(expectedItems == null ? "" : expectedItems, indexedItems.getContent().stream()
                .map(item -> String.valueOf(ids.indexOf(item.getId()) + 1)).collect(Collectors.joining(" ")));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "rating>x | Invalid numeric value for operator GREATER_THAN: x",
            "rating>NaN | Invalid numeric value for operator GREATER_THAN: NaN",
            "id:abc | Invalid id: abc",
            "id:1.5 | Invalid id: 1.5",
            "id>abc | Invalid id: abc" })
    void findItemsSearchInvalid(String search, String message) throws EntityNotFoundException {
        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);
        SearchCriteria searchCriteria = SearchCriteriaParser.parse(search);

        // WHEN
        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> datasetService.findItems(dataset, searchCriteria, PageRequest.of(0, 10)));

        // THEN: Spring wraps the exceptions of the repositories
        Throwable cause = NestedExceptionUtils.getMostSpecificCause(exception);
        assertInstanceOf(IllegalArgumentException.class, cause);
        assertEquals(message, cause.getMessage());
    }

    @Test
    void findItemsSortedByNumber() throws EntityNotFoundException, IOException, EntityExistsException {
        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);
        List<Long> ids = addItems(dataset, 5);
        addTag(dataset, ids.get(0), "rating", 10L);
        addTag(dataset, ids.get(1), "rating", 2.5d);
        addTag(dataset, ids.get(2), "rating", 11L);
        addTag(dataset, ids.get(3), "rating", 3L);
        addTag(dataset, ids.get(4), "rating", 9L);
        entityManager.flush();

        // WHEN & THEN
        List<Long> expectedIds = List.of(ids.get(1), ids.get(3), ids.get(4), ids.get(0), ids.get(2));
        assertEquals(expectedIds, findAllPages(dataset, Sort.by("rating").ascending()));
        assertEquals(expectedIds.reversed(), findAllPages(dataset, Sort.by("rating").descending()));
    }

    @Test
    void findItemsSortedByTagWithSeveralValues() throws EntityNotFoundException, IOException, EntityExistsException {
        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);
        List<Long> ids = addItems(dataset, 4);
        addTag(dataset, ids.get(0), "rating", 3L);
        addTag(dataset, ids.get(0), "rating", 11L);
        addTag(dataset, ids.get(1), "rating", 9L);
        addTag(dataset, ids.get(0), "person", "Pere");
        addTag(dataset, ids.get(0), "person", "Anna");
        addTag(dataset, ids.get(1), "person", "Joan");
        entityManager.flush();

        for (String tagName : List.of("rating", "person")) {
            // WHEN & THEN: the lowest value counts in ascending order, and the greatest in descending order
            assertEquals(List.of(ids.get(2), ids.get(3), ids.get(0), ids.get(1)),
                    findAllPages(dataset, Sort.by(tagName).ascending()), tagName);
            assertEquals(List.of(ids.get(0), ids.get(1), ids.get(2), ids.get(3)),
                    findAllPages(dataset, Sort.by(tagName).descending()), tagName);
        }
    }

    @Test
    void findItemsSortedByTagAndThenByAnotherField()
            throws EntityNotFoundException, IOException, EntityExistsException {
        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);
        List<Long> ids = addItems(dataset, 3);
        addTag(dataset, ids.get(0), "rating", 3L);
        addTag(dataset, ids.get(0), "rating", 11L);
        addTag(dataset, ids.get(1), "rating", 3L);
        addTag(dataset, ids.get(2), "rating", 2L);
        entityManager.flush();

        // WHEN & THEN
        assertEquals(List.of(ids.get(2), ids.get(1), ids.get(0)),
                findAllPages(dataset, Sort.by("rating").ascending().and(Sort.by("filename").descending())));
    }

    @Test
    void findDistinctValuesByTagNameIgnoresTheOrder()
            throws EntityNotFoundException, IOException, EntityExistsException {
        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);
        List<Long> ids = addItems(dataset, 2);
        addTag(dataset, ids.get(0), "person", "Pau");
        addTag(dataset, ids.get(1), "person", "Anna");
        entityManager.flush();

        // WHEN
        Page<String> values = datasetService.findDistinctValuesByTagName(dataset, "person",
                PageRequest.of(0, 10, Sort.by("textValue").descending()));

        // THEN
        assertEquals(List.of("Anna", "Pau"), values.getContent());
    }

    @Test
    void findItemsSearchWithSort() throws EntityNotFoundException, IOException, EntityExistsException {
        final String FILENAME1 = "IMG_VALID.jpg";
        final String FILENAME2 = "IMG_NO_DATE.jpg";

        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);
        IndexedItem item1 = datasetService.addItem(dataset, ItemType.IMAGE, FILENAME1, TestHelper.getImageResource(FILENAME1));
        IndexedItem item2 = datasetService.addItem(dataset, ItemType.IMAGE, FILENAME2, TestHelper.getImageResource(FILENAME2));

        datasetService.addItemTag(dataset, item1.getId(), new TagImpl("duplicated", "true"));
        datasetService.addItemTag(dataset, item1.getId(), new TagImpl("duplicated.group", "group1"));
        datasetService.addItemTag(dataset, item2.getId(), new TagImpl("duplicated", "false"));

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

        // WHEN
        Dataset updatedDataset = datasetService.update(dataset.getId(), changed -> changed.setDescription(DESC));

        // required to execute @PreUpdate on Dataset
        entityManager.flush();

        // THEN
        assertNotNull(updatedDataset.getCreation());
        assertNotNull(updatedDataset.getModification());
        assertNotNull(updatedDataset.getDescription());
        assertEquals(DESC, updatedDataset.getDescription());
    }

    @Test
    void updateStartsFromTheCurrentValues() throws EntityNotFoundException, IOException {
        // GIVEN: renamed after it was read
        Long datasetId = datasetService.findByName(DATASET_TEST_NAME).getId();
        datasetService.update(datasetId, changed -> changed.setDescription("old description"));
        entityManager.flush();
        List<String> seen = new ArrayList<>();
        renameInTheDatabase(datasetId, "renamed");

        // WHEN
        datasetService.update(datasetId, changed -> {
            seen.add(changed.getName() + " " + changed.getDescription());
            changed.setDescription("new description");
        });

        // THEN
        entityManager.clear();
        Dataset dataset = datasetService.findById(datasetId);
        assertEquals(List.of("renamed old description"), seen);
        assertEquals("renamed", dataset.getName());
        assertEquals("new description", dataset.getDescription());
    }

    @Test
    void lockReadsTheCurrentNameWithoutTheItems() throws IOException, EntityExistsException, EntityNotFoundException {
        // GIVEN: a dataset with photos, read before it is renamed
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);
        addItems(dataset, 2);
        entityManager.flush();
        entityManager.clear();
        datasetService.findById(dataset.getId());
        renameInTheDatabase(dataset.getId(), "renamed");
        Statistics statistics = entityManager.getEntityManager().getEntityManagerFactory()
                .unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();

        // WHEN
        Dataset locked;
        try {
            locked = datasetIndexer.lock(dataset.getId());
        } finally {
            statistics.setStatisticsEnabled(false);
        }

        // THEN
        assertEquals("renamed", locked.getName());
        assertEquals(0, statistics.getEntityStatistics(IndexedItemEntity.class.getName()).getLoadCount());
        assertEquals(1, statistics.getEntityStatistics(DatasetEntity.class.getName()).getLoadCount());
    }

    @Test
    void lockOfADatasetThatDoesNotExist() {
        EntityNotFoundException e = assertThrows(EntityNotFoundException.class, () -> datasetIndexer.lock(0L));
        assertEquals("db.indexer.dataset.id_not_found", e.getMessage());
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
                new TagImpl(TAG_NAME, TAG_VALUE)));

        assertEquals(1, dataset.getItems().size());
        indexedItem = dataset.getItems().iterator().next();

        Set<Tag> tags = indexedItem.getTags();
        assertNotNull(tags);
        assertEquals(87, tags.size());

        // WHEN
        datasetService.reindex(dataset, indexedItem.getId());

        // THEN
        tags = datasetService.findItemById(dataset, indexedItem.getId()).getTags();
        assertNotNull(tags);
        assertEquals(86, tags.size());
    }

    @Test
    void reindexKeepsTheTagsThatAreNotAutomatic() throws IOException, EntityExistsException, EntityNotFoundException {
        // GIVEN
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);
        Long itemId = addItems(dataset, 1).get(0);
        datasetService.addItemTag(dataset, itemId,
                new TagImpl("person", "Anna", null, new BoundingBoxImpl(1, 2, 30, 40)));
        addTag(dataset, itemId, "km", 10.5d);
        addTag(dataset, itemId, Tag.FAVORITE_NAME, "user");
        List<String> ownTags = describeTags(itemId, false);
        List<String> automaticTags = describeTags(itemId, true);
        assertEquals(3, ownTags.size());

        // WHEN
        datasetService.reindex(datasetService.findByName(DATASET_TEST_NAME), itemId);

        // THEN
        assertEquals(ownTags, describeTags(itemId, false));
        assertEquals(automaticTags.size(), describeTags(itemId, true).size());
        assertTrue(describeTags(itemId, true).stream().noneMatch(automaticTags::contains), "They are not read again");
    }

    @Test
    void updateChangeName() throws EntityNotFoundException, IOException {
        // GIVEN
        final String DATASET_TEST_NEW_NAME = "othername";
        Dataset dataset = datasetService.findByName(DATASET_TEST_NAME);

        // WHEN
        datasetService.update(dataset.getId(), changed -> changed.setName(DATASET_TEST_NEW_NAME));

        // THEN
        assertNotNull(datasetService.findByName(DATASET_TEST_NEW_NAME));
    }

    @Test
    void changeAndDeleteDatasetWithPlainObjects() throws IOException, EntityExistsException, EntityNotFoundException {
        // GIVEN: a dataset with a photo, and the plain object that another module would make for it
        Long datasetId = datasetService.create(new DatasetImpl("plain")).getId();
        Dataset dataset = plainDataset(datasetId, "changed");
        dataset.setDescription("new description");
        addItems(dataset, 1);
        entityManager.clear();

        // WHEN & THEN
        datasetService.update(datasetId, changed -> {
            changed.setName(dataset.getName());
            changed.setDescription(dataset.getDescription());
        });
        entityManager.clear();
        Dataset changedDataset = datasetService.findById(datasetId);
        assertEquals("changed", changedDataset.getName());
        assertEquals("new description", changedDataset.getDescription());
        assertEquals(1, changedDataset.getItems().size());

        // WHEN & THEN
        entityManager.clear();
        datasetService.delete(dataset);
        assertThrows(EntityNotFoundException.class, () -> datasetService.findById(datasetId));
        assertThrows(EntityNotFoundException.class, () -> datasetService.delete(dataset));
    }

    @Test
    void itemsWithPlainObjects() throws IOException, EntityExistsException, EntityNotFoundException {
        // GIVEN
        Dataset dataset = plainDataset(datasetService.findByName(DATASET_TEST_NAME).getId(), DATASET_TEST_NAME);
        Long itemId = addItems(dataset, 1).get(0);
        String hash = datasetService.findItemById(dataset, itemId).getHash();
        BoundingBox boundingBox = new BoundingBoxImpl(1, 2, 30, 40);

        // WHEN: the text of the value is a number, because of the type that is asked for
        Long tagId = datasetService.addItemTag(dataset, itemId, new TagImpl("person", "7", ValueType.LONG, boundingBox));
        Long sameTagId = datasetService.addItemTag(dataset, itemId, new TagImpl("person", 7L));

        // THEN
        entityManager.clear();
        assertEquals(tagId, sameTagId);
        Tag tag = findTag(dataset, itemId, tagId);
        assertEquals(ValueType.LONG, tag.getValueType());
        assertEquals(7L, tag.getValue());
        assertEquals("1 2 30 40", "%d %d %d %d".formatted(tag.getBoundingBox().getMinX(), tag.getBoundingBox().getMinY(),
                tag.getBoundingBox().getWidth(), tag.getBoundingBox().getHeight()));

        PageRequest page = PageRequest.of(0, 10);
        assertEquals(itemId, datasetService.findItemByHash(dataset, hash).getId());
        assertEquals(1, datasetService.findItems(dataset, page).getTotalElements());
        assertEquals(1, datasetService.findItems(dataset, SearchCriteriaParser.parse("person:7"), page).getTotalElements());
        assertEquals(1, datasetService.findItemTagsByName(dataset, "person", page).getTotalElements());
        assertEquals(List.of("7"), datasetService.findDistinctValuesByTagName(dataset, "person", page).getContent());

        // WHEN & THEN
        datasetService.reindex(dataset, itemId);
        datasetService.deleteItemTag(dataset, itemId, tagId);
        entityManager.clear();
        assertNull(findTag(dataset, itemId, tagId));
        datasetService.deleteItem(dataset, itemId);
        assertEquals(0, datasetService.findItems(dataset, page).getTotalElements());
    }

    @Test
    void tagInfoWithPlainObjects() throws EntityExistsException, EntityNotFoundException {
        // GIVEN
        TagInfo tagInfo = new TagInfoImpl();
        tagInfo.setTagName("rating");
        tagInfo.setAlias("stars");
        tagInfo.setType(ValueType.LONG);
        Long tagInfoId = tagInfoService.create(tagInfo).getId();

        // WHEN
        TagInfo changedTagInfo = new TagInfoImpl();
        changedTagInfo.setTagName("score");
        changedTagInfo.setDescription("From 1 to 5");
        changedTagInfo.setType(ValueType.DOUBLE);
        tagInfoService.update(tagInfoId, changedTagInfo);

        // THEN
        entityManager.flush();
        entityManager.clear();
        TagInfo persistedTagInfo = tagInfoService.findById(tagInfoId);
        assertEquals("score", persistedTagInfo.getTagName());
        assertEquals("From 1 to 5", persistedTagInfo.getDescription());
        assertNull(persistedTagInfo.getAlias());
        assertEquals(ValueType.DOUBLE, persistedTagInfo.getType());
        assertFalse(persistedTagInfo.getSortable());
    }

    /** As another transaction would do it, without the session knowing. */
    private void renameInTheDatabase(Long datasetId, String name) {
        entityManager.getEntityManager().createNativeQuery("update dataset set name = ?1 where id = ?2")
                .setParameter(1, name).setParameter(2, datasetId).executeUpdate();
    }

    private Dataset plainDataset(Long id, String name) {
        Dataset dataset = new DatasetImpl(name);
        dataset.setId(id);
        return dataset;
    }

    private List<Long> addItems(Dataset dataset, int count) throws IOException, EntityExistsException {
        List<Long> ids = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            ids.add(datasetService.addItem(dataset, ItemType.IMAGE, "photo" + i + ".jpg",
                    TestHelper.getImageResource("IMG_VALID.jpg", i)).getId());
        }
        return ids;
    }

    private void addTag(Dataset dataset, Long itemId, String name, Object value) throws EntityNotFoundException {
        datasetService.addItemTag(dataset, itemId, new TagImpl(name, value));
    }

    private Tag findTag(Dataset dataset, Long itemId, Long tagId) throws EntityNotFoundException {
        return datasetService.findItemById(dataset, itemId).getTags().stream()
                .filter(tag -> tag.getId().equals(tagId)).findFirst().orElse(null);
    }

    /** Adds a tag with the value 5, and its definition with an alias. */
    private void addTagWithAlias(Dataset dataset, Long itemId, String name, String alias)
            throws EntityNotFoundException, EntityExistsException {
        TagInfo tagInfo = new TagInfoImpl();
        tagInfo.setTagName(name);
        tagInfo.setAlias(alias);
        tagInfo.setType(ValueType.LONG);
        tagInfoService.create(tagInfo);
        addTag(dataset, itemId, name, 5L);
    }

    /** The ids of the items of every page, with pages of two items. */
    private List<Long> findAllPages(Dataset dataset, Sort sort) {
        List<Long> ids = new ArrayList<>();
        Page<IndexedItem> page = datasetService.findItems(dataset, PageRequest.of(0, 2, sort));
        page.forEach(item -> ids.add(item.getId()));
        while (page.hasNext()) {
            page = datasetService.findItems(dataset, page.nextPageable());
            page.forEach(item -> ids.add(item.getId()));
        }
        return ids;
    }

    /** The tags of an item as they are in the database, only the automatic ones or only the others. */
    private List<String> describeTags(Long itemId, boolean automatic) throws EntityNotFoundException {
        entityManager.flush();
        entityManager.clear();
        return datasetService.findItemById(datasetService.findByName(DATASET_TEST_NAME), itemId).getTags().stream()
                .filter(tag -> tag.getName().startsWith(Tagger.TAG_PREFIX) == automatic)
                .map(tag -> "%d %s=%s %s".formatted(tag.getId(), tag.getName(), tag.getValue(),
                        describeBox(tag.getBoundingBox())))
                .sorted().toList();
    }

    private String describeBox(BoundingBox box) {
        return box == null ? "" : "[%d,%d %dx%d]".formatted(box.getMinX(), box.getMinY(), box.getWidth(), box.getHeight());
    }

}
