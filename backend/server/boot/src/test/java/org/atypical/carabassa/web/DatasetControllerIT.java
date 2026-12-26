package org.atypical.carabassa.web;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import org.apache.commons.codec.digest.DigestUtils;
import org.apache.commons.io.IOUtils;
import static org.assertj.core.api.Assertions.assertThat;
import org.atypical.carabassa.core.service.DatasetService;
import org.atypical.carabassa.core.service.TagInfoService;
import org.atypical.carabassa.restapi.representation.model.DatasetEditableRepresentation;
import org.atypical.carabassa.restapi.representation.model.DatasetEntityRepresentation;
import org.atypical.carabassa.restapi.representation.model.TagEditableRepresentation;
import org.atypical.carabassa.restapi.representation.model.TagEntityRepresentation;
import org.hamcrest.Matchers;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.startsWith;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.log;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;

import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class DatasetControllerIT {

    private final String FILE_NAME = "IMG_VALID.jpg";
    private final static String ITEM_HASH = "f127c350588b861e813c45118b74aaec";
    private final static String DATASET_NAME = "dataset_name";
    private final static String DATASET_DESC = "dataset_desc";
    private final static Long TAG_ID = 3L;
    private final static String TAG_NAME = "tag_name";
    private final static String TAG_VALUE = "tag_value";
    // where the photo of the tests is, in the folder of its dataset
    private final static String PHOTO_DIR = "image/archived/2005/01/17/";
    private final static String SMALL_WEBP = "UklGRiIAAABXRUJQVlA4IBYAAAAwAQCdASoBAAEADsD+JaQAA3AAAAAA";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private DatasetService datasetService;

    @Autowired
    private TagInfoService tagInfoService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Value("${carabassa.repodir}")
    private Path repoDir;

    @Value("${carabassa.tempdir}")
    private Path tempDir;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setup() throws IOException {
        datasetService.deleteAll();
        tagInfoService.findAll(Pageable.unpaged()).forEach(tagInfo -> tagInfoService.delete(tagInfo.getId()));
    }

    @Test
    void createOK() throws Exception {
        createDataset();
    }

    @Test
    void createAlreadyExists() throws Exception {
        // Given
        String json = objectMapper.writeValueAsString(new DatasetEditableRepresentation(DATASET_NAME, "desc"));

        createDataset();

        // When / Then
        mvc.perform(post("/api/dataset") //
                .contentType(MediaType.APPLICATION_JSON).content(json)) //
                .andExpect(status().isConflict()) //
                .andExpect(jsonPath("$.message").value("Dataset name=dataset_name already exists")) //
                .andDo(log());
    }

    @Test
    void createNameNotValid() throws Exception {
        mvc.perform(post("/api/dataset").header(HttpHeaders.ACCEPT_LANGUAGE, "ca") //
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"my photos\"}")) //
                .andExpect(status().isBadRequest()) //
                .andExpect(jsonPath("$.message").value("Nom de dataset no vàlid"));
    }

    @Test
    void createInvalid() throws Exception {
        // Given
        String json = objectMapper.writeValueAsString(new DatasetEditableRepresentation(null, "desc"));

        // When / Then
        mvc.perform(post("/api/dataset") //
                .contentType(MediaType.APPLICATION_JSON).content(json)) //
                .andExpect(status().isBadRequest()) //
                .andExpect(jsonPath("$.message").value("name: Dataset name cannot be empty")) //
                .andDo(log());
    }

    @Test
    void createWhenItsFolderExists() throws Exception {
        Files.createDirectories(repoDir.resolve("dataset").resolve(DATASET_NAME));

        mvc.perform(post("/api/dataset") //
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"" + DATASET_NAME + "\"}")) //
                .andExpect(status().isConflict());

        mvc.perform(get("/api/dataset/name/{datasetName}", DATASET_NAME)).andExpect(status().isNotFound());
    }

    @Test
    void deleteAllOrNothing() throws Exception {
        // Given
        Integer datasetId = createDataset();
        Integer itemId = addItem(datasetId, FILE_NAME);

        // When / Then
        checkAllOrNothing(datasetId, delete("/api/dataset/{datasetId}", datasetId),
                "dataset/.deleted-" + datasetId + "/file", itemId);

        mvc.perform(get("/api/dataset/{datasetId}", datasetId)).andExpect(status().isNotFound());
        assertThat(files()).isEmpty();
    }

    @Test
    void deleteOK() throws Exception {
        // Given
        Integer datasetId = createDataset();

        // When / Then
        mvc.perform(delete("/api/dataset/{datasetId}", datasetId)) //
                .andExpect(status().isNoContent()) //
                .andDo(log());
    }

    @Test
    void deleteNotFound() throws Exception {
        mvc.perform(delete("/api/dataset/{datasetId}", 999)) //
                .andExpect(status().isNotFound()) //
                .andExpect(jsonPath("$.message").value("Dataset id=999 not found")) //
                .andDo(log());
    }

    @Test
    void findAllOK() throws Exception {
        // Given
        createDataset();

        // When / Then
        mvc.perform(get("/api/dataset?page=0&size=10")) //
                .andExpect(status().isOk()) //
                .andExpect(jsonPath("$._embedded.datasetEntityRepresentationList", hasSize(1))) //
                .andExpect(jsonPath("$._embedded.datasetEntityRepresentationList.[0].name", is(DATASET_NAME))) //
                .andExpect(jsonPath("$.page.size", is(10))) //
                .andExpect(jsonPath("$.page.totalElements", is(1))) //
                .andExpect(jsonPath("$._links").exists()) //
                .andDo(log());
    }

    @Test
    void findByIdOK() throws Exception {
        // Given
        Integer datasetId = createDataset();

        // When / Then
        mvc.perform(get("/api/dataset/{datasetId}", datasetId)) //
                .andExpect(status().isOk()) //
                .andExpect(jsonPath("$.id").exists()) //
                .andExpect(jsonPath("$.name", is(DATASET_NAME))) //
                .andExpect(jsonPath("$.description", is(DATASET_DESC)))
                .andExpect(jsonPath("$.creation").exists()) //
                .andExpect(jsonPath("$.modification").isEmpty()) //
                .andDo(log());
    }

    @Test
    void findByIdNotFound() throws Exception {
        mvc.perform(get("/api/dataset/{datasetId}", 0)) //
                .andExpect(status().isNotFound()) //
                .andExpect(jsonPath("$.message").value("Dataset id=0 not found")) //
                .andDo(log());
    }

    @Test
    void findByNameOK() throws Exception {
        // Given
        createDataset();

        // When / Then
        mvc.perform(get("/api/dataset/name/{datasetName}", DATASET_NAME)) //
                .andExpect(status().isOk()) //
                .andExpect(jsonPath("$.id").exists()) //
                .andExpect(jsonPath("$.name", is(DATASET_NAME))) //
                .andExpect(jsonPath("$.description", is(DATASET_DESC))) //
                .andExpect(jsonPath("$.creation").exists()) //
                .andExpect(jsonPath("$.modification").isEmpty()) //
                .andDo(log());
    }

    @Test
    void findByNameNotFound() throws Exception {
        mvc.perform(get("/api/dataset/name/{datasetName}", "none")) //
                .andExpect(status().isNotFound()) //
                .andExpect(jsonPath("$.message").value("Dataset name=none not found")) //
                .andDo(log());
    }

    @Test
    void updateOK() throws Exception {
        // Given
        final String DATASET_NEW_NAME = "dataset_new_name";
        String json = objectMapper.writeValueAsString(new DatasetEntityRepresentation(DATASET_NEW_NAME));

        Integer datasetId = createDataset();

        // When
        mvc.perform(put("/api/dataset/{datasetId}", datasetId) //
                .contentType(MediaType.APPLICATION_JSON).content(json)) //
                .andExpect(status().isNoContent()) //
                .andDo(log());

        // Then
        mvc.perform(get("/api/dataset/name/{datasetName}", DATASET_NEW_NAME)) //
                .andExpect(status().isOk()) //
                .andExpect(jsonPath("$.id").exists()) //
                .andExpect(jsonPath("$.name", is(DATASET_NEW_NAME))) //
                .andExpect(jsonPath("$.creation").exists()) //
                .andExpect(jsonPath("$.modification").exists()) //
                .andDo(log());
    }

    @Test
    void updateNameNotValid() throws Exception {
        // Given
        Integer datasetId = createDataset();
        String json = objectMapper.writeValueAsString(new DatasetEntityRepresentation("my photos"));

        // When
        mvc.perform(put("/api/dataset/{datasetId}", datasetId) //
                .contentType(MediaType.APPLICATION_JSON).content(json)) //
                .andExpect(status().isBadRequest()) //
                .andExpect(jsonPath("$.message").value("Dataset name not valid"));

        // Then
        mvc.perform(get("/api/dataset/{datasetId}", datasetId)) //
                .andExpect(status().isOk()) //
                .andExpect(jsonPath("$.name", is(DATASET_NAME)));
    }

    @Test
    void updateNameExists() throws Exception {
        // Given
        Integer datasetId = createDataset();
        String json = objectMapper.writeValueAsString(new DatasetEditableRepresentation("other", "desc"));
        mvc.perform(post("/api/dataset") //
                .contentType(MediaType.APPLICATION_JSON).content(json)) //
                .andExpect(status().isCreated());

        // When
        mvc.perform(put("/api/dataset/{datasetId}", datasetId) //
                .contentType(MediaType.APPLICATION_JSON).content(json)) //
                .andExpect(status().isConflict()) //
                .andExpect(jsonPath("$.message").value("Dataset name=other already exists"));

        // Then
        mvc.perform(get("/api/dataset/{datasetId}", datasetId)) //
                .andExpect(status().isOk()) //
                .andExpect(jsonPath("$.name", is(DATASET_NAME))) //
                .andExpect(jsonPath("$.description", is(DATASET_DESC)));
    }

    @Test
    void updateAllOrNothing() throws Exception {
        // Given
        Integer datasetId = createDataset();
        Integer itemId = addItem(datasetId, FILE_NAME);

        // When / Then
        checkAllOrNothing(datasetId, put("/api/dataset/{datasetId}", datasetId) //
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"new_name\"}"), //
                "dataset/new_name/file", itemId);

        mvc.perform(get("/api/dataset/{datasetId}", datasetId)).andExpect(jsonPath("$.name", is("new_name")));
        checkContent(datasetId, itemId, getItemContent(FILE_NAME));
    }

    @Test
    void updateNotFound() throws Exception {
        // Given
        String json = objectMapper.writeValueAsString(new DatasetEntityRepresentation(DATASET_NAME));

        // When / Then
        mvc.perform(put("/api/dataset/{datasetId}", 0) //
                .contentType(MediaType.APPLICATION_JSON) //
                .content(json)) //
                .andExpect(status().isNotFound()) //
                .andExpect(jsonPath("$.message").value("Dataset id=0 not found")) //
                .andDo(log());
    }

    @Test
    void findItemsOK() throws Exception {
        // Given
        Integer datasetId = createDataset();

        addItem(datasetId, FILE_NAME);

        // When / Then
        mvc.perform(get("/api/dataset/{datasetId}/item?page=0&size=10", datasetId)) //
                .andExpect(status().isOk()) //
                .andExpect(jsonPath("$._embedded.itemRepresentationList", hasSize(1))) //
                .andExpect(jsonPath("$._embedded.itemRepresentationList.[0].id").exists()) //
                .andExpect(jsonPath("$.page.size", is(10))) //
                .andExpect(jsonPath("$.page.totalElements", is(1))) //
                .andExpect(jsonPath("$._links").exists()) //
                .andDo(log());
    }

    @Test
    void findItemsDatasetEmpty() throws Exception {
        // Given
        Integer datasetId = createDataset();

        // When / Then
        mvc.perform(get("/api/dataset/{datasetId}/item?size=10", datasetId)) //
                .andExpect(status().isOk()) //
                .andExpect(jsonPath("$.page.size", is(10))) //
                .andExpect(jsonPath("$.page.totalElements", is(0))) //
                .andExpect(jsonPath("$._links").exists()) //
                .andDo(log());
    }

    @Test
    void findItemOK() throws Exception {
        // Given
        Integer datasetId = createDataset();
        Integer itemId = addItem(datasetId, FILE_NAME);

        // When / Then
        mvc.perform(get("/api/dataset/{datasetId}/item/{itemId}", datasetId, itemId)) //
                .andExpect(status().isOk()) //
                .andExpect(jsonPath("$.id", is(itemId))) //
                .andExpect(jsonPath("$.type", is("image"))) //
                .andExpect(jsonPath("$.filename", is(FILE_NAME))) //
                .andExpect(jsonPath("$.format", is("jpg"))) //
                .andExpect(jsonPath("$.hash", is(ITEM_HASH))) //
                .andExpect(jsonPath("$.creation").exists()) //
                .andExpect(jsonPath("$.modification").isEmpty()) //
                .andExpect(jsonPath("$.archiveTime", is("2005-01-17T15:20:40Z"))) //
                .andExpect(jsonPath("$.tags", hasSize(86))) //
                .andDo(log());
    }

    @Test
    void findItemDatasetNotFound() throws Exception {
        mvc.perform(get("/api/dataset/{datasetId}/item/{itemId}", 0, 0)) //
                .andExpect(status().isNotFound()) //
                .andExpect(jsonPath("$.message").value("Dataset id=0 not found")) //
                .andDo(log());
    }

    @Test
    void findItemNotFound() throws Exception {
        // Given
        Integer datasetId = createDataset();

        // When / Then
        mvc.perform(get("/api/dataset/{datasetId}/item/{itemId}", datasetId, 0)) //
                .andExpect(status().isNotFound()) //
                .andExpect(jsonPath("$.message").value("Item id=0 not found")) //
                .andDo(log());
    }

    @Test
    void findDatasetItemTagsByNameOK() throws Exception {
        // Given
        Integer datasetId = createDataset();
        Integer itemId = addItem(datasetId, FILE_NAME);
        addItemTag(datasetId, itemId, TAG_NAME, TAG_VALUE);
        addItemTag(datasetId, itemId, TAG_NAME, TAG_VALUE + "_2");

        // When / Then
        mvc.perform(get("/api/dataset/{datasetId}/item/tag/{tagName}?page=0&size=10", datasetId, TAG_NAME)) //
                .andExpect(status().isOk()) //
                .andExpect(jsonPath("$._embedded.itemTagEntityRepresentationList", hasSize(2))) //
                .andExpect(jsonPath("$._embedded.itemTagEntityRepresentationList.[0].itemId").exists()) //
                .andExpect(jsonPath("$._embedded.itemTagEntityRepresentationList.[0].tagId").exists()) //
                .andExpect(jsonPath("$._embedded.itemTagEntityRepresentationList.[0].tagName", is(TAG_NAME))) //
                .andExpect(jsonPath("$.page.size", is(10))) //
                .andExpect(jsonPath("$.page.totalElements", is(2))) //
                .andDo(log());
    }

    @Test
    void existsItemOK() throws Exception {
        // Given
        Integer datasetId = createDataset();
        addItem(datasetId, FILE_NAME);

        // When / Then
        mvc.perform(get("/api/dataset/{datasetId}/item/exists/{hash}", datasetId, ITEM_HASH)) //
                .andExpect(status().isOk()) //
                .andDo(log());
    }

    @Test
    void existsItemNotFound() throws Exception {
        // Given
        Integer datasetId = createDataset();

        // When / Then
        mvc.perform(get("/api/dataset/{datasetId}/item/exists/{hash}", datasetId, "none")) //
                .andExpect(status().isNotFound()) //
                .andExpect(jsonPath("$.message").value("Item hash=none not found")) //
                .andDo(log());
    }

    @Test
    void findItemContentOK() throws Exception {
        // Given
        Integer datasetId = createDataset();
        Integer itemId = addItem(datasetId, FILE_NAME);

        // When / Then
        mvc.perform(get("/api/dataset/{datasetId}/item/{itemId}/content", datasetId, itemId)) //
                .andExpect(status().isOk()) //
                .andExpect(content().contentType("image/jpg"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + FILE_NAME + "\""))
                .andExpect(content().string(Matchers.notNullValue())) //
                .andDo(log());
    }

    @Test
    void findItemThumbnailOK() throws Exception {
        // Given
        Integer datasetId = createDataset();
        Integer itemId = addItem(datasetId, FILE_NAME);

        // When / Then
        mvc.perform(get("/api/dataset/{datasetId}/item/{itemId}/thumbnail", datasetId, itemId)) //
                .andExpect(status().isOk()) //
                .andExpect(content().contentType("image/jpg"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"." + ITEM_HASH + "_thumb.jpg\""))
                .andExpect(content().string(Matchers.notNullValue())) //
                .andDo(log());
    }

    @Test
    void findItemThumbnailEmpty() throws Exception {
        // Given
        Integer datasetId = createDataset();
        Integer itemId = addItem(datasetId, FILE_NAME);
        Path thumbnail = photoPath("." + ITEM_HASH + "_thumb.jpg");
        long size = Files.size(thumbnail);
        Files.write(thumbnail, new byte[0]);

        // When
        findThumbnail(datasetId, itemId);

        // Then
        assertThat(size).isPositive();
        assertThat(thumbnail).hasSize(size);
    }

    @Test
    void findItemThumbnailTiff() throws Exception {
        // Given
        Integer datasetId = createDataset();
        Integer itemId = addItem(datasetId, "red.tiff", "image/tiff", redImage("tiff"));

        // When / Then
        checkRed(findThumbnail(datasetId, itemId));
    }

    @Test
    void findItemThumbnailShortVideo() throws Exception {
        // Given: half a second
        Integer datasetId = createDataset();
        Integer itemId = addItem(datasetId, "red.mp4", "video/mp4", redVideo("0.5"));

        // When / Then: the first image
        checkRed(findThumbnail(datasetId, itemId));
    }

    @Test
    void itemsWithoutThumbnail() throws Exception {
        // Given: a photo that Java cannot read, and a video with only the first bytes
        byte[] photo = Base64.getDecoder().decode(SMALL_WEBP);
        byte[] video = "\0\0\0\30ftypisom\0\0\2\0isommp41".getBytes(StandardCharsets.ISO_8859_1);
        Integer datasetId = createDataset();

        // When
        Integer photoId = addItem(datasetId, "photo.webp", "image/webp", photo);
        Integer videoId = addItem(datasetId, "video.mp4", "video/mp4", video);

        // Then: a generic image for each type
        checkContent(datasetId, photoId, photo);
        checkContent(datasetId, videoId, video);
        BufferedImage photoThumbnail = findThumbnail(datasetId, photoId);
        BufferedImage videoThumbnail = findThumbnail(datasetId, videoId);
        assertThat(photoThumbnail.getRGB(10, 10)).isEqualTo(videoThumbnail.getRGB(10, 10));
        assertThat(photoThumbnail.getRGB(90, 75)).isNotEqualTo(videoThumbnail.getRGB(90, 75));
        assertThat(files().keySet()).noneMatch(file -> file.contains("_thumb"));

        for (Integer itemId : List.of(photoId, videoId)) {
            mvc.perform(delete("/api/dataset/{datasetId}/item/{itemId}", datasetId, itemId)) //
                    .andExpect(status().isNoContent());
        }
    }

    @Test
    void addItemOK() throws Exception {
        // Given
        Integer datasetId = createDataset();

        // When / Then
        addItem(datasetId, FILE_NAME);
    }

    @Test
    void addItemExisting() throws Exception {
        // Given
        final String ITEM_NAME = "IMG_VALID2.jpg";
        final byte[] FILE_CONTENT = getItemContent(FILE_NAME);

        Integer datasetId = createDataset();

        addItem(datasetId, ITEM_NAME);

        MockMultipartFile file = new MockMultipartFile("file", FILE_NAME, "image/jpg", FILE_CONTENT);

        // When / Then
        mvc.perform(multipart("/api/dataset/{datasetId}/item", datasetId).file(file)) //
                .andExpect(status().isConflict()) //
                .andExpect(jsonPath("$.message").value("Item hash=" + ITEM_HASH + " already exists")) //
                .andDo(log());
    }

    @Test
    void addItemExistingInAnotherDataset() throws Exception {
        // Given
        addItem(createDataset(), FILE_NAME);
        MvcResult result = mvc.perform(post("/api/dataset") //
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"other\"}")) //
                .andExpect(status().isCreated()) //
                .andReturn();
        Integer otherDatasetId = JsonPath.read(result.getResponse().getContentAsString(), "$.id");

        MockMultipartFile file = new MockMultipartFile("file", FILE_NAME, "image/jpg", getItemContent(FILE_NAME));

        // When / Then
        mvc.perform(multipart("/api/dataset/{datasetId}/item", otherDatasetId).file(file)) //
                .andExpect(status().isConflict()) //
                .andExpect(jsonPath("$.message").value("Item hash=" + ITEM_HASH + " already exists"));
    }

    @Test
    void addItemAllOrNothing() throws Exception {
        // Given
        Integer datasetId = createDataset();
        MockMultipartFile file = new MockMultipartFile("file", FILE_NAME, "image/jpg", getItemContent(FILE_NAME));

        // When / Then
        checkAllOrNothing(datasetId, multipart("/api/dataset/{datasetId}/item", datasetId).file(file),
                "dataset/" + DATASET_NAME + "/" + PHOTO_DIR + ITEM_HASH + ".jpg/file", null);

        mvc.perform(get("/api/dataset/{datasetId}/item/exists/{hash}", datasetId, ITEM_HASH)).andExpect(status().isOk());
        assertThat(photoPath(ITEM_HASH + ".jpg")).hasBinaryContent(getItemContent(FILE_NAME));
    }

    @Test
    void addItemThatWasLeftByAnError() throws Exception {
        // Given: its file is there, but the database does not have it
        Integer datasetId = createDataset();
        Files.createDirectories(photoPath(""));
        Files.write(photoPath(ITEM_HASH + ".jpg"), getItemContent(FILE_NAME));

        // When / Then
        checkContent(datasetId, addItem(datasetId, FILE_NAME), getItemContent(FILE_NAME));
    }

    @Test
    void addItemRejectedByTheDatabase() throws Exception {
        // Given: a name that does not fit in its column
        Integer datasetId = createDataset();
        MockMultipartFile file = new MockMultipartFile("file", "a".repeat(300) + ".jpg", "image/jpg",
                getItemContent(FILE_NAME));

        // When
        mvc.perform(multipart("/api/dataset/{datasetId}/item", datasetId).file(file)) //
                .andExpect(status().isConflict());

        // Then
        assertThat(files()).isEmpty();
        assertThat(tempDir).isEmptyDirectory();
    }

    @Test
    void addItemWithoutFile() throws Exception {
        mvc.perform(multipart("/api/dataset/{datasetId}/item", createDataset())) //
                .andExpect(status().isBadRequest()) //
                .andExpect(jsonPath("$.message").value("Required part 'file' is not present."));
    }

    @Test
    void addItemWithoutMultipart() throws Exception {
        mvc.perform(post("/api/dataset/{datasetId}/item", createDataset()) //
                .contentType(MediaType.APPLICATION_JSON).content("{}")) //
                .andExpect(status().isBadRequest()) //
                .andExpect(jsonPath("$.message").value("Current request is not a multipart request"));
    }

    @Test
    void addItemOfAnotherType() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "notes.txt", "text/plain", "my notes".getBytes());

        mvc.perform(multipart("/api/dataset/{datasetId}/item", createDataset()).file(file)) //
                .andExpect(status().isBadRequest()) //
                .andExpect(jsonPath("$.message").value("File type not supported: text/plain"));
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, 1, 100 })
    void addItemIncomplete(int length) throws Exception {
        byte[] content = Arrays.copyOf(getItemContent(FILE_NAME), length);
        MockMultipartFile file = new MockMultipartFile("file", FILE_NAME, "image/jpg", content);

        mvc.perform(multipart("/api/dataset/{datasetId}/item", createDataset()).file(file)) //
                .andExpect(status().isBadRequest()) //
                .andExpect(jsonPath("$.message").value(startsWith("Error processing content image: ")));
    }

    @Test
    void addItemInvalid() throws Exception {
        // Given
        final String FILE_NAME_INVALID = "IMG_INVALID.jpg";
        final byte[] FILE_CONTENT = getItemContent(FILE_NAME_INVALID);

        Integer datasetId = createDataset();

        MockMultipartFile file = new MockMultipartFile("file", FILE_NAME_INVALID, "image/jpg", FILE_CONTENT);

        // When / Then
        mvc.perform(multipart("/api/dataset/{datasetId}/item", datasetId).file(file)) //
                .andExpect(status().isBadRequest()) //
                .andExpect(jsonPath("$.message").value("Error processing content image: File format could not be determined")) //
                .andDo(log());
    }

    @Test
    void addItemLeavesNoTemporaryFile() throws Exception {
        // Given
        Integer datasetId = createDataset();

        // When / Then
        addItem(datasetId, FILE_NAME);
        assertThat(tempDir).isEmptyDirectory();

        // When / Then: it exists, and it is not a photo
        for (String name : List.of(FILE_NAME, "IMG_INVALID.jpg")) {
            MockMultipartFile file = new MockMultipartFile("file", name, "image/jpg", getItemContent(name));
            mvc.perform(multipart("/api/dataset/{datasetId}/item", datasetId).file(file)) //
                    .andExpect(status().is4xxClientError());
            assertThat(tempDir).isEmptyDirectory();
        }
    }

    @Test
    void addItemTagOK() throws Exception {
        // Given
        Integer datasetId = createDataset();
        Integer itemId = addItem(datasetId, FILE_NAME);

        // When / Then
        addItemTag(datasetId, itemId);
    }

    @Test
    void addItemTagRepeated() throws Exception {
        // Given
        Integer datasetId = createDataset();
        Integer itemId = addItem(datasetId, FILE_NAME);
        Integer tagId = addItemTag(datasetId, itemId, "rating", "\"LONG\"", "\"5\"");

        // When / Then: it is the same number, whether it comes as a text or as a number
        assertThat(addItemTag(datasetId, itemId, "rating", "\"LONG\"", "\"5\"")).isEqualTo(tagId);
        assertThat(addItemTag(datasetId, itemId, "rating", "null", "5")).isEqualTo(tagId);
        assertThat(findTagValues(datasetId, itemId, "rating")).containsExactly("5");

        // When / Then: another value or another name is another tag
        assertThat(addItemTag(datasetId, itemId, "rating", "null", "\"5\"")).isNotEqualTo(tagId);
        assertThat(addItemTag(datasetId, itemId, "score", "null", "5")).isNotEqualTo(tagId);
        assertThat(findTagValues(datasetId, itemId, "rating")).containsExactlyInAnyOrder("5", "\"5\"");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            // type | value | value that is saved | text to show it and to search by it
            "null | \"Anna\" | \"Anna\" | Anna",
            "null | 7 | 7 | 7",
            "null | 1234.567 | 1234.567 | 1,234.57",
            "null | true | true | true",
            "null | \"2024-02-29\" | \"2024-02-29T00:00:00Z\" | 2024-02-29",
            "null | \"2024-02-29T23:30:15Z\" | \"2024-02-29T23:30:15Z\" | 2024-02-29",
            "null | \"2024-02-30\" | \"2024-02-30\" | 2024-02-30",
            "null | \"1234.567\" | \"1234.567\" | 1234.567",
            "\"STRING\" | \"2024-02-29\" | \"2024-02-29\" | 2024-02-29",
            "\"STRING\" | 7 | \"7\" | 7",
            "\"LONG\" | \"7\" | 7 | 7",
            "\"LONG\" | 7.9 | 7 | 7",
            "\"DOUBLE\" | \"1234.567\" | 1234.567 | 1,234.57",
            "\"DOUBLE\" | 7 | 7.0 | 7",
            "\"BOOLEAN\" | \"yes\" | true | true",
            "\"BOOLEAN\" | \"Anna\" | false | false",
            "\"DATE\" | \"2024-02-29\" | \"2024-02-29T00:00:00Z\" | 2024-02-29" })
    void addItemTagValues(String type, String value, String savedValue, String text) throws Exception {
        // Given
        Integer datasetId = createDataset();
        Integer itemId = addItem(datasetId, FILE_NAME);

        // When
        addItemTag(datasetId, itemId, TAG_NAME, type, value);

        // Then
        assertThat(findTagValues(datasetId, itemId, TAG_NAME)).containsExactly(savedValue);
        mvc.perform(get("/api/dataset/{datasetId}/item/tag/{tagName}/values", datasetId, TAG_NAME)) //
                .andExpect(status().isOk()) //
                .andExpect(jsonPath("$._embedded.stringList", is(List.of(text))));
    }

    @ParameterizedTest
    @ValueSource(strings = { "null", "\"STRING\"" })
    void addItemTagLongText(String type) throws Exception {
        // Given
        Integer datasetId = createDataset();
        Integer itemId = addItem(datasetId, FILE_NAME);

        // When
        Integer tagId = addItemTag(datasetId, itemId, TAG_NAME, type, "\"" + "a".repeat(300) + "\"");

        // Then: it is cut, and it is the same tag as the text that is already cut
        String cutText = "\"" + "a".repeat(255) + "\"";
        assertThat(findTagValues(datasetId, itemId, TAG_NAME)).containsExactly(cutText);
        assertThat(addItemTag(datasetId, itemId, TAG_NAME, type, cutText)).isEqualTo(tagId);
    }

    @Test
    void addItemTagInvalid() throws Exception {
        // Given
        String json = objectMapper.writeValueAsString(new TagEntityRepresentation(TAG_ID, null, TAG_VALUE));

        Integer datasetId = createDataset();

        Integer itemId = addItem(datasetId, FILE_NAME);

        // When / Then
        mvc.perform(post("/api/dataset/{datasetId}/item/{itemId}/tag", datasetId, itemId) //
                .contentType(MediaType.APPLICATION_JSON).content(json)) //
                .andExpect(status().isBadRequest()) //
                .andDo(log());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            // type | value | message
            "INTEGER | 1 | Invalid tag type: INTEGER",
            "LONG | many | Invalid number value: many",
            "DOUBLE | 1,5 | Invalid number value: 1,5",
            "DATE | 2024-02-30 | Invalid date value: 2024-02-30" })
    void addItemTagWithTypeInvalid(String type, String value, String message) throws Exception {
        // Given
        Integer datasetId = createDataset();
        Integer itemId = addItem(datasetId, FILE_NAME);
        String json = objectMapper.writeValueAsString(new TagEditableRepresentation(TAG_NAME, value, null, type));

        // When / Then
        mvc.perform(post("/api/dataset/{datasetId}/item/{itemId}/tag", datasetId, itemId) //
                .contentType(MediaType.APPLICATION_JSON).content(json)) //
                .andExpect(status().isBadRequest()) //
                .andExpect(jsonPath("$.message").value(message));
    }

    @Test
    void addItemTagWithTypeInvalidToMissingItem() throws Exception {
        // When / Then: the value is wrong for any item, so it does not matter that this one does not exist
        mvc.perform(post("/api/dataset/{datasetId}/item/{itemId}/tag", createDataset(), 999) //
                .contentType(MediaType.APPLICATION_JSON) //
                .content("{\"name\":\"steps\",\"value\":\"many\",\"type\":\"LONG\"}")) //
                .andExpect(status().isBadRequest()) //
                .andExpect(jsonPath("$.message").value("Invalid number value: many"));
    }

    @Test
    void addItemTagNullValueInvalid() throws Exception {
        // Given
        String json = objectMapper.writeValueAsString(new TagEntityRepresentation(TAG_ID, TAG_NAME, null));

        Integer datasetId = createDataset();
        Integer itemId = addItem(datasetId, FILE_NAME);

        // When / Then
        mvc.perform(post("/api/dataset/{datasetId}/item/{itemId}/tag", datasetId, itemId) //
                .contentType(MediaType.APPLICATION_JSON).content(json)) //
                .andExpect(status().isBadRequest()) //
                .andDo(log());
    }

    @Test
    void deleteItemOK() throws Exception {
        // Given
        Integer datasetId = createDataset();
        Integer itemId = addItem(datasetId, FILE_NAME);

        // When / Then
        mvc.perform(delete("/api/dataset/{datasetId}/item/{itemId}", datasetId, itemId)) //
                .andExpect(status().isNoContent()) //
                .andDo(log());
    }

    @Test
    void deleteItemAllOrNothing() throws Exception {
        // Given
        Integer datasetId = createDataset();
        Integer itemId = addItem(datasetId, FILE_NAME);

        // When / Then
        checkAllOrNothing(datasetId, delete("/api/dataset/{datasetId}/item/{itemId}", datasetId, itemId),
                "trash/" + DATASET_NAME, itemId);

        mvc.perform(get("/api/dataset/{datasetId}/item/{itemId}", datasetId, itemId)).andExpect(status().isNotFound());
        assertThat(files()).hasSize(3).allSatisfy((file, hash) -> assertThat(file).startsWith("trash/"));
    }

    @Test
    void deleteItemNotFound() throws Exception {
        // Given
        Integer datasetId = createDataset();

        // When / Then
        mvc.perform(delete("/api/dataset/{datasetId}/item/{itemId}", datasetId, 0)) //
                .andExpect(status().isNotFound()) //
                .andExpect(jsonPath("$.message").value("Item id=0 not found")) //
                .andDo(log());
    }

    @Test
    void deleteItemTagOK() throws Exception {
        // Given
        Integer datasetId = createDataset();
        Integer itemId = addItem(datasetId, FILE_NAME);
        Integer tagId = addItemTag(datasetId, itemId);

        // When / Then
        mvc.perform(delete("/api/dataset/{datasetId}/item/{itemId}/tag/{tagId}", datasetId, itemId, tagId)) //
                .andExpect(status().isNoContent()) //
                .andDo(log());
    }

    @Test
    void deleteItemTagNotFound() throws Exception {
        // Given
        Integer datasetId = createDataset();
        Integer itemId = addItem(datasetId, FILE_NAME);

        // When / Then
        mvc.perform(delete("/api/dataset/{datasetId}/item/{itemId}/tag/{tagId}", datasetId, itemId, 0)) //
                .andExpect(status().isNotFound()) //
                .andExpect(jsonPath("$.message").value("Tag id=0 not found")) //
                .andDo(log());
    }

    @Test
    void reindexOK() throws Exception {
        // Given
        Integer datasetId = createDataset();
        Integer itemId = addItem(datasetId, FILE_NAME);

        // When / Then
        mvc.perform(put("/api/dataset/{datasetId}/item/{itemId}/reindex", datasetId, itemId)) //
                .andExpect(status().isNoContent()) //
                .andDo(log());
    }

    @Test
    void reindexAllOrNothing() throws Exception {
        // Given: another photo in its file, so the name of the file, which is its hash, has to change
        Integer datasetId = createDataset();
        Integer itemId = addItem(datasetId, FILE_NAME);
        byte[] newContent = redImage("jpg");
        String newHash = DigestUtils.md5Hex(newContent);
        Files.write(photoPath(ITEM_HASH + ".jpg"), newContent);

        // When / Then
        checkAllOrNothing(datasetId, put("/api/dataset/{datasetId}/item/{itemId}/reindex", datasetId, itemId),
                "dataset/" + DATASET_NAME + "/image/not_archived/" + newHash + ".jpg/file", itemId);

        mvc.perform(get("/api/dataset/{datasetId}/item/{itemId}", datasetId, itemId)) //
                .andExpect(jsonPath("$.hash", is(newHash)));
        checkContent(datasetId, itemId, newContent);
        checkRed(findThumbnail(datasetId, itemId));
        assertThat(files().keySet()).hasSize(3).allMatch(file -> file.contains(newHash));
    }

    @Test
    void reindexWhenOnlyTheExtensionChanges() throws Exception {
        // Given: an earlier version gave another extension to these photos
        Integer datasetId = createDataset();
        Integer itemId = addItem(datasetId, FILE_NAME);
        Map<String, String> files = files();
        jdbcTemplate.update("update item set format = 'jpeg' where id = ?", itemId);
        Files.move(photoPath(ITEM_HASH + ".jpg"), photoPath(ITEM_HASH + ".jpeg"));

        // When
        mvc.perform(put("/api/dataset/{datasetId}/item/{itemId}/reindex", datasetId, itemId)) //
                .andExpect(status().isNoContent());

        // Then: the photo has its new name, and the rest of its files are still there
        assertThat(files()).hasSize(3).isEqualTo(files);
    }

    @Test
    void createTagInfoOnlyWithNameAndType() throws Exception {
        // When
        Integer tagInfoId = createTagInfo("{\"tagName\":\"rating\",\"type\":\"LONG\"}");

        // Then
        mvc.perform(get("/api/tag-info/{tagInfoId}", tagInfoId)) //
                .andExpect(status().isOk()) //
                .andExpect(jsonPath("$.internal", is(false))) //
                .andExpect(jsonPath("$.sortable", is(false))) //
                .andExpect(jsonPath("$.showInHelp", is(false)));
    }

    @Test
    void tagInfoRepeated() throws Exception {
        // Given
        createTagInfo("{\"tagName\":\"rating\",\"type\":\"LONG\",\"alias\":\"stars\"}");
        Integer tagInfoId = createTagInfo("{\"tagName\":\"person\",\"type\":\"STRING\",\"alias\":\"who\"}");
        String sameName = "{\"tagName\":\"rating\",\"type\":\"STRING\"}";
        String sameAlias = "{\"tagName\":\"score\",\"type\":\"STRING\",\"alias\":\"stars\"}";

        // When / Then
        for (MockHttpServletRequestBuilder request : List.of(post("/api/tag-info"),
                put("/api/tag-info/{tagInfoId}", tagInfoId))) {
            mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(sameName)) //
                    .andExpect(status().isConflict()) //
                    .andExpect(jsonPath("$.message").value("Tag name=rating already exists"));
            mvc.perform(request.content(sameAlias)) //
                    .andExpect(status().isConflict()) //
                    .andExpect(jsonPath("$.message").value("Tag alias=stars already exists"));
        }
        // it does not exist, and this goes before any conflict
        mvc.perform(put("/api/tag-info/{tagInfoId}", 999).contentType(MediaType.APPLICATION_JSON).content(sameName)) //
                .andExpect(status().isNotFound()) //
                .andExpect(jsonPath("$.message").value("TagInfo id=999 not found"));

        // When / Then: with its own name and its own alias, it is not repeated
        mvc.perform(put("/api/tag-info/{tagInfoId}", tagInfoId).contentType(MediaType.APPLICATION_JSON) //
                .content("{\"tagName\":\"person\",\"type\":\"STRING\",\"alias\":\"who\",\"sortable\":true}")) //
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/tag-info/{tagInfoId}", tagInfoId)) //
                .andExpect(jsonPath("$.tagName", is("person"))) //
                .andExpect(jsonPath("$.alias", is("who"))) //
                .andExpect(jsonPath("$.sortable", is(true)));
    }

    @Test
    void findFavorites() throws Exception {
        // Given: a favorite photo of this user in each dataset, one of another user, and one that is of nobody
        Integer datasetId = createDataset();
        Integer otherDatasetId = JsonPath.read(mvc.perform(post("/api/dataset") //
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"other\"}")) //
                .andReturn().getResponse().getContentAsString(), "$.id");
        Integer itemId = addItem(datasetId, "b.png", "image/png", redImage("png"));
        Integer otherItemId = addItem(otherDatasetId, "a.jpg", "image/jpeg", getItemContent(FILE_NAME));
        Integer itemIdOfAnotherUser = addItem(datasetId, "c.gif", "image/gif", redImage("gif"));
        addItem(datasetId, "d.jpg", "image/jpeg", redImage("jpg"));
        addItemTag(datasetId, itemId, "favorite", "anonymousUser");
        addItemTag(otherDatasetId, otherItemId, "favorite", "anonymousUser");
        addItemTag(datasetId, itemIdOfAnotherUser, "favorite", "anna");

        // When / Then
        mvc.perform(get("/api/user/favorite?sort=filename")) //
                .andExpect(status().isOk()) //
                .andExpect(jsonPath("$.page.totalElements", is(2))) //
                .andExpect(jsonPath("$._embedded.itemRepresentationList[*].id", is(List.of(otherItemId, itemId))));
    }

    @Test
    void updateTagInfoType() throws Exception {
        // Given
        MvcResult result = mvc.perform(post("/api/tag-info") //
                .contentType(MediaType.APPLICATION_JSON).content("{\"tagName\":\"rating\",\"type\":\"STRING\"}")) //
                .andExpect(status().isCreated()) //
                .andReturn();
        Integer tagInfoId = JsonPath.read(result.getResponse().getContentAsString(), "$.id");

        // When / Then
        mvc.perform(put("/api/tag-info/{tagInfoId}", tagInfoId) //
                .contentType(MediaType.APPLICATION_JSON).content("{\"tagName\":\"rating\",\"type\":\"DOUBLE\"}")) //
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/tag-info/{tagInfoId}", tagInfoId)) //
                .andExpect(status().isOk()) //
                .andExpect(jsonPath("$.type", is("DOUBLE")));

        // When / Then: the type is required
        mvc.perform(put("/api/tag-info/{tagInfoId}", tagInfoId) //
                .contentType(MediaType.APPLICATION_JSON).content("{\"tagName\":\"rating\"}")) //
                .andExpect(status().isBadRequest()) //
                .andExpect(jsonPath("$.message").value("type: Tag type cannot be null"));
        mvc.perform(get("/api/tag-info/{tagInfoId}", tagInfoId)) //
                .andExpect(jsonPath("$.type", is("DOUBLE")));

        mvc.perform(delete("/api/tag-info/{tagInfoId}", tagInfoId)).andExpect(status().isNoContent());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            // body | message
            "{} | tagName: Tag name cannot be empty, type: Tag type cannot be null",
            "{\"tagName\":\"rating\",\"type\":\"INTEGER\"} | type: Invalid value INTEGER",
            "{\"tagName\": | Failed to read request" })
    void createTagInfoInvalid(String json, String message) throws Exception {
        mvc.perform(post("/api/tag-info").contentType(MediaType.APPLICATION_JSON).content(json)) //
                .andExpect(status().isBadRequest()) //
                .andExpect(jsonPath("$.message").value(message));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            // request | status | message
            "/api/dataset/{id}/item?search=rating>x | 400 | Invalid numeric value for operator GREATER_THAN: x",
            "/api/dataset/{id}/item?search=on:2020-13-45 | 400 | Error parsing date value 2020-13-45",
            "/api/dataset/{id}/item?search=id:abc | 400 | Invalid id: abc",
            "/api/dataset?sort=unknown | 400 | No property 'unknown' found for type 'DatasetEntity'",
            "/api/dataset/{id}/item/tag/person?sort=unknown | 400 | Invalid request",
            "/api/dataset/abc | 400 | Failed to convert 'datasetId' with value: 'abc'",
            "/api/dataset/1234567 | 404 | Dataset id=1234567 not found",
            "/api/unknown | 404 | No static resource api/unknown." })
    void findInvalid(String url, int status, String message) throws Exception {
        mvc.perform(get(url, createDataset())) //
                .andExpect(status().is(status)) //
                .andExpect(jsonPath("$.message").value(message));
    }

    @Test
    void urlRejectedBeforeTheApi() throws Exception {
        mvc.perform(get(URI.create("/api//dataset"))) //
                .andExpect(status().isBadRequest()) //
                .andExpect(jsonPath("$.message").value(containsString("//"))) //
                .andExpect(jsonPath("$.path").value("/api//dataset"));
    }

    @Test
    void methodNotAllowed() throws Exception {
        mvc.perform(patch("/api/dataset")) //
                .andExpect(status().isMethodNotAllowed()) //
                .andExpect(jsonPath("$.message").value("Method 'PATCH' is not supported."));
    }

    @Test
    void errorFormat() throws Exception {
        // the thumbnails are asked for as an image, and the CLI reads this format of the date
        mvc.perform(get("/api/dataset/{datasetId}/item/1/thumbnail", 0).accept(MediaType.IMAGE_PNG)) //
                .andExpect(status().isNotFound()) //
                .andExpect(content().contentType(MediaType.APPLICATION_JSON)) //
                .andExpect(jsonPath("$.timestamp").value(matchesPattern("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d\\.\\d{3}Z"))) //
                .andExpect(jsonPath("$.status").value(404)) //
                .andExpect(jsonPath("$.error").value("Not Found")) //
                .andExpect(jsonPath("$.message").value("Dataset id=0 not found")) //
                .andExpect(jsonPath("$.path").value("/api/dataset/0/item/1/thumbnail"));
    }

    /**
     * The request fails while there is a file in its way, without changing anything: neither the files nor what the API
     * answers. Without that file, it works.
     */
    private void checkAllOrNothing(Integer datasetId, RequestBuilder request, String fileInTheWay, Integer itemId)
            throws Exception {
        List<String> urls = new ArrayList<>(List.of("/api/dataset", "/api/dataset/" + datasetId + "/item?includeTags=true"));
        if (itemId != null) {
            urls.add("/api/dataset/" + datasetId + "/item/" + itemId);
        }
        List<String> answers = new ArrayList<>();
        for (String url : urls) {
            answers.add(mvc.perform(get(url)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        }
        Map<String, String> files = files();
        Path obstacle = repoDir.resolve(fileInTheWay);
        Files.createDirectories(obstacle.getParent());
        Files.createFile(obstacle);

        mvc.perform(request) //
                .andExpect(status().isInternalServerError()) //
                .andExpect(jsonPath("$.message").value("Unexpected error"));

        Files.delete(obstacle);
        Files.delete(obstacle.getParent());
        assertThat(files()).isEqualTo(files);
        assertThat(tempDir).isEmptyDirectory();
        for (int i = 0; i < urls.size(); i++) {
            mvc.perform(get(urls.get(i))).andExpect(status().isOk()).andExpect(content().json(answers.get(i)));
        }
        if (itemId != null) {
            mvc.perform(get("/api/dataset/{datasetId}/item/{itemId}/content", datasetId, itemId)).andExpect(status().isOk());
        }

        mvc.perform(request).andExpect(status().is2xxSuccessful());
    }

    /** The files of the repository, with their hash. */
    private Map<String, String> files() throws IOException {
        Map<String, String> files = new TreeMap<>();
        if (Files.exists(repoDir)) {
            try (Stream<Path> paths = Files.walk(repoDir)) {
                for (Path path : paths.filter(Files::isRegularFile).toList()) {
                    files.put(repoDir.relativize(path).toString(), DigestUtils.md5Hex(Files.readAllBytes(path)));
                }
            }
        }
        return files;
    }

    private Path photoPath(String fileName) {
        return repoDir.resolve("dataset").resolve(DATASET_NAME).resolve(PHOTO_DIR).resolve(fileName);
    }

    private void checkContent(Integer datasetId, Integer itemId, byte[] expected) throws Exception {
        mvc.perform(get("/api/dataset/{datasetId}/item/{itemId}/content", datasetId, itemId)) //
                .andExpect(status().isOk()) //
                .andExpect(content().bytes(expected));
    }

    private BufferedImage findThumbnail(Integer datasetId, Integer itemId) throws Exception {
        MvcResult result = mvc.perform(get("/api/dataset/{datasetId}/item/{itemId}/thumbnail", datasetId, itemId)) //
                .andExpect(status().isOk()) //
                .andExpect(content().contentType("image/jpg")) //
                .andReturn();
        BufferedImage thumbnail = ImageIO.read(new ByteArrayInputStream(result.getResponse().getContentAsByteArray()));
        assertThat(thumbnail).isNotNull();
        return thumbnail;
    }

    private void checkRed(BufferedImage thumbnail) {
        Color color = new Color(thumbnail.getRGB(10, 10));
        assertThat(color.getRed()).isGreaterThan(200);
        assertThat(color.getGreen()).isLessThan(50);
    }

    private byte[] redImage(String format) throws IOException {
        BufferedImage image = new BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.RED);
        graphics.fillRect(0, 0, 40, 30);
        graphics.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertThat(ImageIO.write(image, format, out)).isTrue();
        return out.toByteArray();
    }

    /** Skips the test where ffmpeg is not installed. */
    private byte[] redVideo(String seconds) throws Exception {
        Path video = Files.createTempFile("red", ".mp4");
        try {
            Process process = new ProcessBuilder("ffmpeg", "-y", "-f", "lavfi", "-i",
                    "color=red:size=40x30:rate=10:duration=" + seconds, "-c:v", "mpeg4", video.toString())
                    .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            assertThat(process.waitFor()).isZero();
            return Files.readAllBytes(video);
        } catch (IOException e) {
            return Assumptions.abort("ffmpeg is not installed");
        } finally {
            Files.delete(video);
        }
    }

    private Integer createDataset() throws Exception {
        DatasetEntityRepresentation dataset = new DatasetEntityRepresentation(DATASET_NAME);
        dataset.setDescription(DATASET_DESC);
        String json = objectMapper.writeValueAsString(dataset);

        MvcResult result = mvc.perform(post("/api/dataset") //
                .contentType(MediaType.APPLICATION_JSON).content(json)) //
                .andExpect(status().isCreated()) //
                .andExpect(jsonPath("$.id").exists()) //
                .andDo(log())
                .andReturn();

        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private Integer addItem(Integer datasetId, String itemName) throws Exception {
        return addItem(datasetId, itemName, "image/jpg", getItemContent(FILE_NAME));
    }

    private Integer addItem(Integer datasetId, String itemName, String contentType, byte[] content) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", itemName, contentType, content);

        MvcResult result = mvc.perform(multipart("/api/dataset/{datasetId}/item", datasetId).file(file)) //
                .andExpect(status().isCreated()) //
                .andExpect(jsonPath("$.id").exists()) //
                .andDo(log())
                .andReturn();

        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private Integer addItemTag(Integer datasetId, Integer itemId) throws Exception {
        String json = objectMapper
                .writeValueAsString(new TagEntityRepresentation(TAG_ID, TAG_NAME, TAG_VALUE));

        MvcResult result = mvc.perform(post("/api/dataset/{datasetId}/item/{itemId}/tag", datasetId, itemId) //
                .contentType(MediaType.APPLICATION_JSON).content(json)) //
                .andExpect(status().isCreated()) //
                .andExpect(jsonPath("$.id").exists()) //
                .andDo(log())
                .andReturn();

        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private Integer addItemTag(Integer datasetId, Integer itemId, String tagName, String tagValue) throws Exception {
        String json = objectMapper
                .writeValueAsString(new TagEntityRepresentation(TAG_ID, tagName, tagValue));

        MvcResult result = mvc.perform(post("/api/dataset/{datasetId}/item/{itemId}/tag", datasetId, itemId) //
                .contentType(MediaType.APPLICATION_JSON).content(json)) //
                .andExpect(status().isCreated()) //
                .andExpect(jsonPath("$.id").exists()) //
                .andDo(log())
                .andReturn();

        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    /** With the type and the value as they are written in JSON. */
    private Integer addItemTag(Integer datasetId, Integer itemId, String tagName, String type, String value)
            throws Exception {
        MvcResult result = mvc.perform(post("/api/dataset/{datasetId}/item/{itemId}/tag", datasetId, itemId) //
                .contentType(MediaType.APPLICATION_JSON) //
                .content("{\"name\":\"%s\",\"type\":%s,\"value\":%s}".formatted(tagName, type, value))) //
                .andExpect(status().isCreated()) //
                .andReturn();

        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    /** The values of an item for a tag, as they are written in JSON. */
    private List<String> findTagValues(Integer datasetId, Integer itemId, String tagName) throws Exception {
        MvcResult result = mvc.perform(get("/api/dataset/{datasetId}/item/{itemId}", datasetId, itemId)) //
                .andExpect(status().isOk()) //
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("tags").valueStream() //
                .filter(tag -> tagName.equals(tag.get("name").asString())) //
                .map(tag -> tag.get("value").toString()).toList();
    }

    private Integer createTagInfo(String json) throws Exception {
        MvcResult result = mvc.perform(post("/api/tag-info") //
                .contentType(MediaType.APPLICATION_JSON).content(json)) //
                .andExpect(status().isCreated()) //
                .andReturn();

        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private byte[] getItemContent(String filename) throws IOException {
        return IOUtils.toByteArray(new ClassPathResource("images/" + filename).getInputStream());
    }
}
