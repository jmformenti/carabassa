package org.atypical.carabassa.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.atypical.carabassa.core.exception.EntityExistsException;
import org.atypical.carabassa.core.exception.OperationNotAllowedException;
import org.atypical.carabassa.core.model.Dataset;
import org.atypical.carabassa.core.model.impl.DatasetImpl;
import org.atypical.carabassa.core.service.DatasetService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

/** The tools as an agent calls them, without authentication. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:mcp;DB_CLOSE_ON_EXIT=FALSE")
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
public class McpServerIT {

    @Autowired
    private MockMvc mvc;

    @MockitoSpyBean
    private DatasetService datasetService;

    private Long photosId;
    private Long familyId;

    @BeforeEach
    public void createDatasets() throws Exception {
        datasetService.deleteAll();
        photosId = createDataset("photos", "Holidays");
        familyId = createDataset("family", null);
    }

    @Test
    public void listOfTools() throws Exception {
        String answer = send("tools/list", "{}");

        assertThat(JsonPath.<List<String>>read(answer, "$.result.tools[*].name"))
                .containsExactlyInAnyOrder("list_datasets", "get_dataset", "get_dataset_by_name");
        assertThat(JsonPath.<List<Map<String, Object>>>read(answer, "$.result.tools[*].annotations"))
                .allSatisfy(marks -> assertThat(marks).containsEntry("readOnlyHint", true)
                        .containsEntry("destructiveHint", false).containsEntry("openWorldHint", false));
    }

    @Test
    public void toolsGiveTheDataOfTheApi() throws Exception {
        Map<String, Object> photos = datasetOfTheApi(photosId);
        Map<String, Object> family = datasetOfTheApi(familyId);

        assertThat(result("list_datasets", "{}"))
                .isEqualTo(Map.of("items", List.of(photos, family), "page", 0, "size", 20, "total", 2));
        assertThat(result("list_datasets", "{\"page\":1,\"size\":1}"))
                .isEqualTo(Map.of("items", List.of(family), "page", 1, "size", 1, "total", 2));
        assertThat(result("get_dataset", "{\"datasetId\":" + photosId + "}")).isEqualTo(photos);
        assertThat(result("get_dataset_by_name", "{\"datasetName\":\"family\"}")).isEqualTo(family);
    }

    @Test
    public void pageHas100ElementsAtMost() throws Exception {
        assertThat(result("list_datasets", "{\"size\":100}")).containsEntry("size", 100);
        assertThat(result("list_datasets", "{\"size\":101}")).containsEntry("size", 100);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "get_dataset         | {\"datasetId\":0}         | Dataset id=0 not found",
            "get_dataset_by_name | {\"datasetName\":\"none\"} | Dataset name=none not found",
            "list_datasets       | {\"size\":0}              | Page size must not be less than one"
    })
    public void agentReadsTheReason(String tool, String arguments, String reason) throws Exception {
        assertThat(error(tool, arguments)).containsOnly(reason);
    }

    @ParameterizedTest
    @MethodSource("failures")
    public void agentReadsWhatTheApiWouldSay(RuntimeException failure, String reason) throws Exception {
        doThrow(failure).when(datasetService).findByName("photos");

        assertThat(error("get_dataset_by_name", "{\"datasetName\":\"photos\"}")).containsOnly(reason);
    }

    public static Stream<Arguments> failures() {
        return Stream.of(
                arguments(new EntityExistsException("Dataset photos already exists"), "Dataset photos already exists"),
                arguments(new OperationNotAllowedException("It cannot be changed"), "It cannot be changed"),
                arguments(new InvalidDataAccessApiUsageException("detail", new IllegalArgumentException("Wrong value")),
                        "Wrong value"),
                arguments(new InvalidDataAccessApiUsageException("detail",
                        new IllegalArgumentException("detail", new IllegalStateException("detail"))), "Invalid request"),
                arguments(new InvalidDataAccessApiUsageException("detail"), "Invalid request"),
                arguments(new DataIntegrityViolationException("detail"), "The request conflicts with existing data"));
    }

    @Test
    public void faultOfTheServerIsOnlyInTheLog(CapturedOutput output) throws Exception {
        doThrow(new IllegalStateException("the disk is full")).when(datasetService).findByName("photos");

        assertThat(error("get_dataset_by_name", "{\"datasetName\":\"photos\"}")).containsOnly("Unexpected error");
        assertThat(output).contains("Unexpected error in the tool get_dataset_by_name", "the disk is full");
    }

    private Long createDataset(String name, String description) throws Exception {
        Dataset dataset = new DatasetImpl(name);
        dataset.setDescription(description);
        return datasetService.create(dataset).getId();
    }

    private Map<String, Object> datasetOfTheApi(Long datasetId) throws Exception {
        return JsonPath.read(mvc.perform(get("/api/dataset/" + datasetId)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$");
    }

    /** What a tool answers, whole: a link or any other field that the API does not have would be there. */
    private Map<String, Object> result(String tool, String arguments) throws Exception {
        return JsonPath.read(call(tool, arguments, false), "$");
    }

    /** The lines of an error, because the library writes the reason twice. */
    private Stream<String> error(String tool, String arguments) throws Exception {
        return call(tool, arguments, true).lines();
    }

    private String call(String tool, String arguments, boolean isError) throws Exception {
        String answer = send("tools/call", "{\"name\":\"" + tool + "\",\"arguments\":" + arguments + "}");
        assertThat(JsonPath.<Boolean>read(answer, "$.result.isError")).as(answer).isEqualTo(isError);
        assertThat(JsonPath.<List<Object>>read(answer, "$.result.content")).hasSize(1);
        return JsonPath.read(answer, "$.result.content[0].text");
    }

    private String send(String method, String params) throws Exception {
        return mvc.perform(post("/mcp").contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                .content("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"" + method + "\",\"params\":" + params + "}"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn().getResponse().getContentAsString();
    }

}
