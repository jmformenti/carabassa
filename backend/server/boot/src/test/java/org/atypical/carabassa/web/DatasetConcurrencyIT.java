package org.atypical.carabassa.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import org.atypical.carabassa.core.component.item.ItemMetadataReader;
import org.atypical.carabassa.core.component.storage.DatasetStorage;
import org.atypical.carabassa.core.model.IndexedItem;
import org.atypical.carabassa.core.service.DatasetService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;

/** A dataset renamed or deleted while another request changes it. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:concurrency;DB_CLOSE_ON_EXIT=FALSE")
@AutoConfigureMockMvc
public class DatasetConcurrencyIT {

    // where the photo of the tests is, in the folder of its dataset
    private static final String PHOTO_DIR = "image/archived/2005/01/17/";
    private static final String PHOTO_HASH = "f127c350588b861e813c45118b74aaec";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoSpyBean
    private DatasetService datasetService;

    @MockitoSpyBean
    private ItemMetadataReader itemMetadataReader;

    @MockitoSpyBean
    private DatasetStorage datasetStorage;

    @Value("${carabassa.repodir}")
    private Path repoDir;

    @Value("${carabassa.tempdir}")
    private Path tempDir;

    /** What another request does once, at the moment of the test. */
    private final AtomicBoolean armed = new AtomicBoolean();

    private Integer datasetId;

    @BeforeEach
    void setup() throws Exception {
        datasetService.deleteAll();
        datasetId = createDataset("photos");
    }

    @Test
    void datasetRenamedWhileItIsDeleted() throws Exception {
        // Given: renamed, and another dataset with its old name and a photo
        Integer[] other = new Integer[2];
        meanwhileAfterFindById(() -> {
            rename(datasetId, "old");
            other[0] = createDataset("photos");
            other[1] = addPhoto(other[0]);
        });

        // When
        mvc.perform(delete("/api/dataset/{datasetId}", datasetId)).andExpect(status().isNoContent());

        // Then
        mvc.perform(get("/api/dataset/{datasetId}", datasetId)).andExpect(status().isNotFound());
        assertThat(repoDir.resolve("dataset/old")).doesNotExist();
        checkPhoto(other[0], other[1]);
    }

    @Test
    void datasetRenamedWhileAPhotoIsUploaded() throws Exception {
        // Given
        meanwhileAfterRead(() -> rename(datasetId, "trips"));

        // When
        Integer itemId = addPhoto(datasetId);

        // Then
        checkPhoto(datasetId, itemId);
        assertThat(repoDir.resolve("dataset/photos")).doesNotExist();
    }

    @Test
    void datasetRenamedWhileAPhotoIsDeleted() throws Exception {
        // Given
        Integer itemId = addPhoto(datasetId);
        meanwhileAfterFindById(() -> rename(datasetId, "trips"));

        // When
        mvc.perform(delete("/api/dataset/{datasetId}/item/{itemId}", datasetId, itemId))
                .andExpect(status().isNoContent());

        // Then: in the trash
        assertThat(repoDir.resolve("trash/trips/" + PHOTO_HASH + ".jpg")).exists();
        assertThat(repoDir.resolve("dataset/trips/" + PHOTO_DIR + PHOTO_HASH + ".jpg")).doesNotExist();
    }

    @Test
    void datasetRenamedWhileAPhotoIsReindexed() throws Exception {
        // Given
        Integer itemId = addPhoto(datasetId);
        meanwhileAfterFindById(() -> rename(datasetId, "trips"));

        // When
        mvc.perform(put("/api/dataset/{datasetId}/item/{itemId}/reindex", datasetId, itemId))
                .andExpect(status().isNoContent());

        // Then
        checkPhoto(datasetId, itemId);
    }

    @Test
    void datasetDeletedWhileAPhotoIsUploaded() throws Exception {
        // Given
        meanwhileAfterRead(() -> mvc.perform(delete("/api/dataset/{datasetId}", datasetId))
                .andExpect(status().isNoContent()));

        // When / Then
        mvc.perform(multipart("/api/dataset/{datasetId}/item", datasetId).file(photo()))
                .andExpect(status().isNotFound());
        assertThat(files(repoDir.resolve("dataset"))).isEmpty();
        assertThat(files(tempDir)).isEmpty();
    }

    @Test
    void parallelUploadsWhileTheDatasetIsRenamed() throws Exception {
        // Given: small photos that differ in their last bytes
        List<byte[]> photos = new ArrayList<>();
        byte[] image = redImage();
        for (int i = 0; i < 24; i++) {
            byte[] photo = Arrays.copyOf(image, image.length + 1);
            photo[image.length] = (byte) i;
            photos.add(photo);
        }
        ExecutorService executor = Executors.newFixedThreadPool(8);
        AtomicBoolean uploading = new AtomicBoolean(true);
        AtomicInteger renamed = new AtomicInteger();
        List<Throwable> failures = new CopyOnWriteArrayList<>();
        Thread renames = new Thread(() -> {
            try {
                while (uploading.get()) {
                    rename(datasetId, "name" + renamed.get());
                    renamed.incrementAndGet();
                }
            } catch (Exception | AssertionError e) {
                failures.add(e);
            }
        });

        // When
        List<Future<Integer>> uploads = new ArrayList<>();
        renames.start();
        try {
            for (byte[] photo : photos) {
                uploads.add(executor.submit(() -> addItem(datasetId, "photo.png", "image/png", photo)));
            }
            for (Future<Integer> upload : uploads) {
                upload.get(1, TimeUnit.MINUTES);
            }
        } finally {
            uploading.set(false);
            renames.join();
            executor.shutdown();
        }

        // Then
        assertThat(failures).isEmpty();
        assertThat(renamed).hasValueGreaterThan(1);
        for (Future<Integer> upload : uploads) {
            mvc.perform(get("/api/dataset/{datasetId}/item/{itemId}/content", datasetId, upload.get()))
                    .andExpect(status().isOk());
        }
        assertThat(files(repoDir.resolve("dataset"))).allMatch(file -> file.startsWith("name"));
    }

    @Test
    void thumbnailIsMadeWithoutATransaction() throws Exception {
        // Given
        List<Boolean> inTransaction = new CopyOnWriteArrayList<>();
        doAnswer(invocation -> {
            inTransaction.add(TransactionSynchronizationManager.isActualTransactionActive());
            return invocation.callRealMethod();
        }).when(datasetStorage).getItemThumbnail(any());

        // When
        Integer itemId = addPhoto(datasetId);

        // Then
        assertThat(inTransaction).containsExactly(false);
        assertThat(repoDir.resolve("dataset/photos/" + PHOTO_DIR + "." + PHOTO_HASH + "_thumb.jpg")).exists();
        checkPhoto(datasetId, itemId);
    }

    @Test
    void uploadDoesNotFailBecauseOfTheThumbnail() throws Exception {
        // Given
        doThrow(new IOException("the thumbnail failed")).when(datasetStorage).getItemThumbnail(any());

        // When / Then
        Integer itemId = addPhoto(datasetId);
        mvc.perform(get("/api/dataset/{datasetId}/item/{itemId}/content", datasetId, itemId))
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "en | The dataset is being changed. Try again",
            "ca | El dataset s'està modificant. Torna-ho a provar",
            "es | El dataset se está modificando. Inténtalo de nuevo"
    })
    void busyDataset(String language, String message) throws Exception {
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(1);
        Thread other = new Thread(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            jdbcTemplate.queryForList("select * from dataset where id = ? for update", datasetId);
            locked.countDown();
            try {
                done.await(1, TimeUnit.MINUTES);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }));
        other.start();
        try {
            assertThat(locked.await(1, TimeUnit.MINUTES)).isTrue();

            // When / Then
            mvc.perform(put("/api/dataset/{datasetId}", datasetId).header(HttpHeaders.ACCEPT_LANGUAGE, language)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"trips\"}"))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.message").value(message));
            mvc.perform(multipart("/api/dataset/{datasetId}/item", datasetId).file(photo())
                    .header(HttpHeaders.ACCEPT_LANGUAGE, language))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.message").value(message));
        } finally {
            done.countDown();
            other.join();
        }

        // Then: nothing changes
        mvc.perform(get("/api/dataset/{datasetId}", datasetId)).andExpect(jsonPath("$.name").value("photos"));
        mvc.perform(get("/api/dataset/{datasetId}/item", datasetId))
                .andExpect(jsonPath("$.page.totalElements").value(0));
        assertThat(files(repoDir.resolve("dataset"))).isEmpty();
    }

    /** Another request, in another thread, after the controller has read the dataset. */
    private void meanwhileAfterFindById(Action action) {
        armed.set(true);
        doAnswer(invocation -> {
            Object dataset = invocation.callRealMethod();
            meanwhile(action);
            return dataset;
        }).when(datasetService).findById(anyLong());
    }

    /** Another request, in another thread, after the metadata of the uploaded file has been read. */
    private void meanwhileAfterRead(Action action) throws IOException {
        armed.set(true);
        doAnswer(invocation -> {
            IndexedItem item = (IndexedItem) invocation.callRealMethod();
            meanwhile(action);
            return item;
        }).when(itemMetadataReader).read(any(), any(), any());
    }

    private void meanwhile(Action action) throws Exception {
        if (!armed.getAndSet(false)) {
            return;
        }
        List<Exception> failures = new CopyOnWriteArrayList<>();
        Thread thread = new Thread(() -> {
            try {
                action.run();
            } catch (Exception | AssertionError e) {
                failures.add(new IllegalStateException(e));
            }
        });
        thread.start();
        thread.join(TimeUnit.MINUTES.toMillis(1));
        if (!failures.isEmpty()) {
            throw failures.getFirst();
        }
    }

    private void rename(Integer id, String name) throws Exception {
        mvc.perform(put("/api/dataset/{datasetId}", id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"" + name + "\"}")).andExpect(status().isNoContent());
    }

    private Integer createDataset(String name) throws Exception {
        return JsonPath.read(mvc.perform(post("/api/dataset").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"" + name + "\"}")).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
    }

    private Integer addPhoto(Integer id) throws Exception {
        return addItem(id, photo());
    }

    private Integer addItem(Integer id, String filename, String contentType, byte[] content) throws Exception {
        return addItem(id, new MockMultipartFile("file", filename, contentType, content));
    }

    private Integer addItem(Integer id, MockMultipartFile file) throws Exception {
        return JsonPath.read(mvc.perform(multipart("/api/dataset/{datasetId}/item", id).file(file))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private MockMultipartFile photo() throws IOException {
        return new MockMultipartFile("file", "IMG_VALID.jpg", "image/jpeg",
                new ClassPathResource("images/IMG_VALID.jpg").getContentAsByteArray());
    }

    private void checkPhoto(Integer id, Integer itemId) throws Exception {
        mvc.perform(get("/api/dataset/{datasetId}/item/{itemId}/content", id, itemId)).andExpect(status().isOk());
        mvc.perform(get("/api/dataset/{datasetId}/item/{itemId}/thumbnail", id, itemId)).andExpect(status().isOk());
    }

    private byte[] redImage() throws IOException {
        BufferedImage image = new BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.RED);
        graphics.fillRect(0, 0, 40, 30);
        graphics.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertThat(ImageIO.write(image, "png", out)).isTrue();
        return out.toByteArray();
    }

    /** The files under a folder, relative to it. */
    private List<String> files(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return List.of();
        }
        try (Stream<Path> paths = Files.walk(dir)) {
            return paths.filter(Files::isRegularFile).map(path -> dir.relativize(path).toString()).toList();
        }
    }

    @FunctionalInterface
    private interface Action {
        void run() throws Exception;
    }

}
