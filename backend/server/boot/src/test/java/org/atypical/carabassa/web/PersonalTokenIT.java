package org.atypical.carabassa.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.apache.commons.codec.digest.DigestUtils;
import org.atypical.carabassa.core.service.DatasetService;
import org.atypical.carabassa.security.service.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

@SpringBootTest(properties = {
        "carabassa.auth.enabled=true",
        "carabassa.auth.jwt.secret=personalTokenITSecretOnlyForTestsThatIsLongEnoughForHmacSha256",
        "spring.datasource.url=jdbc:h2:mem:personaltoken;DB_CLOSE_ON_EXIT=FALSE",
        // with this level, Spring writes every answer in the log
        "logging.level.org.springframework.web.servlet.mvc.method.annotation.RequestResponseBodyMethodProcessor=TRACE"
})
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
public class PersonalTokenIT {

    private static final String DATASET_URL = "/api/dataset";
    private static final String USERS_URL = "/api/auth/users";
    private static final String TOKENS_URL = "/api/auth/me/tokens";

    /** All that the API can do, except reading, asking and the login. */
    private static final List<String> NOT_ALLOWED = List.of(
            "POST /api/dataset", "PUT /api/dataset/1", "DELETE /api/dataset/1",
            "POST /api/dataset/1/item", "PUT /api/dataset/1/item/1/reindex", "DELETE /api/dataset/1/item/1",
            "POST /api/dataset/1/item/1/tag", "DELETE /api/dataset/1/item/1/tag/1",
            "POST /api/tag-info", "PUT /api/tag-info/1", "DELETE /api/tag-info/1",
            "GET /api/auth/users", "POST /api/auth/users", "PUT /api/auth/users/1", "DELETE /api/auth/users/1",
            "GET /api/auth/me/tokens", "POST /api/auth/me/tokens", "DELETE /api/auth/me/tokens/1",
            "PUT /api/auth/me/password", "PUT /api/auth/me/default-dataset", "POST /api/auth/refresh");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private DatasetService datasetService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    public void deleteAll() throws Exception {
        datasetService.deleteAll();
        for (Integer id : ids("admin", USERS_URL, "$[?(@.username != 'admin')].id")) {
            session("admin", delete(USERS_URL + "/" + id)).andExpect(status().isNoContent());
        }
        for (Integer id : ids("admin", TOKENS_URL, "$[*].id")) {
            session("admin", delete(TOKENS_URL + "/" + id)).andExpect(status().isNoContent());
        }
    }

    @Test
    public void createUseAndRevoke() throws Exception {
        String answer = create("admin", "agent").andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name").value("agent"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.token").value(matchesPattern("cbs_[A-Za-z0-9_-]{43}")))
                .andExpect(jsonPath("$.length()").value(4))
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(answer, "$.token");
        token(token, get(DATASET_URL)).andExpect(status().isOk());

        session("admin", delete(TOKENS_URL + "/" + JsonPath.read(answer, "$.id"))).andExpect(status().isNoContent());

        token(token, get(DATASET_URL)).andExpect(status().isUnauthorized());
        session("admin", get(TOKENS_URL)).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    public void listOfTokens() throws Exception {
        createToken("admin", "first");
        createToken("admin", "second");

        session("admin", get(TOKENS_URL)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("second"))
                .andExpect(jsonPath("$[1].name").value("first"))
                .andExpect(jsonPath("$[0].id").isNumber())
                .andExpect(jsonPath("$[0].createdAt").isNotEmpty())
                .andExpect(jsonPath("$[0].length()").value(3));
    }

    @Test
    public void tokenIsOnlyInTheAnswerThatCreatesIt(CapturedOutput output) throws Exception {
        String token = createToken("admin", "agent");
        token(token, get(DATASET_URL)).andExpect(status().isOk());
        token(token + "x", get(DATASET_URL)).andExpect(status().isUnauthorized());
        mvc.perform(get(DATASET_URL).param("token", token)).andExpect(status().isUnauthorized());

        session("admin", get(TOKENS_URL)).andExpect(content().string(not(containsString(token))));
        List<Map<String, Object>> saved = jdbcTemplate.queryForList("select * from PERSONAL_TOKENS");
        assertEquals(1, saved.size());
        assertEquals(DigestUtils.sha256Hex(token), saved.get(0).get("TOKEN_HASH"));
        assertFalse(saved.get(0).containsValue(token), "The token is in the database");
        assertFalse(output.getAll().contains(token), "The token is in the log");
    }

    @Test
    public void tokenReadsAndAsks() throws Exception {
        createUser("anna");
        Integer datasetId = createDataset();
        Integer itemId = createFavorite(datasetId, "anna");
        String token = createToken("anna", "agent");

        token(token, get(DATASET_URL + "/" + datasetId)).andExpect(status().isOk());
        token(token, head(DATASET_URL + "/" + datasetId)).andExpect(status().isOk());
        token(token, get(DATASET_URL + "/" + datasetId + "/item/" + itemId + "/thumbnail")).andExpect(status().isOk());
        // it is the user who reads
        token(token, get("/api/user/favorite")).andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded.itemRepresentationList[*].id").value(itemId));
        // the request arrives, but the tests have no language model
        token(token, json(post(DATASET_URL + "/" + datasetId + "/ask"), "{\"question\":\"photos of 2017\"}"))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    public void tokenCannotDoAnythingElse() throws Exception {
        createUser("anna");

        for (String username : List.of("admin", "anna")) {
            String token = createToken(username, "agent");
            for (String notAllowed : NOT_ALLOWED) {
                String[] parts = notAllowed.split(" ");
                int status = token(token, json(request(HttpMethod.valueOf(parts[0]), parts[1]), "{}"))
                        .andReturn().getResponse().getStatus();
                assertEquals(403, status, notAllowed + " with a token of " + username);
            }
        }
        token(createToken("admin", "other"), get(USERS_URL)).andExpect(message("Access Denied"));
    }

    @Test
    public void mcpServerNeedsATokenOrASession() throws Exception {
        String token = createToken("admin", "agent");

        mvc.perform(listOfTools()).andExpect(status().isUnauthorized());
        token("wrong", listOfTools()).andExpect(status().isUnauthorized());
        token(token + "x", listOfTools()).andExpect(status().isUnauthorized());
        token(token, listOfTools()).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.tools[*].name", hasItem("list_datasets")));
        session("admin", listOfTools()).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.tools[*].name", hasItem("list_datasets")));
    }

    @Test
    public void tokenOfADisabledOrDeletedUser() throws Exception {
        Integer id = createUser("anna");
        String token = createToken("anna", "agent");

        changeUser(id, "anna", false);
        token(token, get(DATASET_URL)).andExpect(status().isUnauthorized());
        changeUser(id, "anna", true);
        token(token, get(DATASET_URL)).andExpect(status().isOk());

        session("admin", delete(USERS_URL + "/" + id)).andExpect(status().isNoContent());
        token(token, get(DATASET_URL)).andExpect(status().isUnauthorized());
    }

    @Test
    public void newNameOrPasswordOfTheUser() throws Exception {
        Integer id = createUser("anna");
        String token = createToken("anna", "agent");

        session("anna", json(put("/api/auth/me/password"), "{\"password\":\"other\"}")).andExpect(status().isNoContent());
        token(token, get(DATASET_URL)).andExpect(status().isOk());

        changeUser(id, "berta", true);
        token(token, get(DATASET_URL)).andExpect(status().isOk());
        session("berta", get(TOKENS_URL)).andExpect(jsonPath("$[*].name").value("agent"));
    }

    @Test
    public void tokenInTheUrl() throws Exception {
        String token = createToken("admin", "agent");

        mvc.perform(get(DATASET_URL).param("token", token)).andExpect(status().isUnauthorized());
        mvc.perform(get(DATASET_URL).param("token", jwtService.generateToken("admin", "ADMIN")))
                .andExpect(status().isOk());
    }

    @Test
    public void tokensOfAnotherUser() throws Exception {
        createUser("anna");
        String token = createToken("anna", "agent");
        Integer id = ids("anna", TOKENS_URL, "$[*].id").get(0);

        session("admin", get(TOKENS_URL)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        session("admin", delete(TOKENS_URL + "/" + id)).andExpect(status().isNotFound())
                .andExpect(message("Token id=" + id + " not found"));

        token(token, get(DATASET_URL)).andExpect(status().isOk());
    }

    @Test
    public void nameOfTheToken() throws Exception {
        createUser("anna");

        create("admin", " ").andExpect(status().isBadRequest()).andExpect(message("name: must not be blank"));
        session("admin", json(post(TOKENS_URL), "{}")).andExpect(status().isBadRequest())
                .andExpect(message("name: must not be blank"));
        create("admin", "a".repeat(101)).andExpect(status().isBadRequest())
                .andExpect(message("name: must have 100 characters at most"));
        create("admin", "a".repeat(100)).andExpect(status().isCreated());

        create("admin", "agent").andExpect(status().isCreated());
        create("admin", "agent").andExpect(status().isConflict())
                .andExpect(message("You already have a token with this name"));
        create("anna", "agent").andExpect(status().isCreated());
    }

    private AbstractMockHttpServletRequestBuilder<?> listOfTools() {
        return json(post("/mcp"), "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}")
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM);
    }

    private String createToken(String username, String name) throws Exception {
        return JsonPath.read(create(username, name).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.token");
    }

    private ResultActions create(String username, String name) throws Exception {
        return session(username, json(post(TOKENS_URL), "{\"name\":\"" + name + "\"}"));
    }

    private Integer createUser(String username) throws Exception {
        return createdId(json(post(USERS_URL),
                "{\"username\":\"" + username + "\",\"password\":\"secret\",\"role\":\"USER\",\"enabled\":true}"));
    }

    private void changeUser(Integer id, String username, boolean enabled) throws Exception {
        session("admin", json(put(USERS_URL + "/" + id),
                "{\"username\":\"" + username + "\",\"role\":\"USER\",\"enabled\":" + enabled + "}")).andExpect(status().isOk());
    }

    private Integer createDataset() throws Exception {
        return createdId(json(post(DATASET_URL), "{\"name\":\"photos\"}"));
    }

    private Integer createFavorite(Integer datasetId, String username) throws Exception {
        String url = DATASET_URL + "/" + datasetId + "/item";
        Integer itemId = createdId(multipart(url).file(new MockMultipartFile("file", "IMG_VALID.jpg", "image/jpg",
                new ClassPathResource("images/IMG_VALID.jpg").getContentAsByteArray())));
        createdId(json(post(url + "/" + itemId + "/tag"), "{\"name\":\"favorite\",\"value\":\"" + username + "\"}"));
        return itemId;
    }

    private Integer createdId(AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
        return JsonPath.read(session("admin", request).andExpect(status().is2xxSuccessful())
                .andReturn().getResponse().getContentAsString(), "$.id");
    }

    private List<Integer> ids(String username, String url, String path) throws Exception {
        return JsonPath.read(session(username, get(url)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), path);
    }

    private ResultActions session(String username, AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
        return token(jwtService.generateToken(username, "admin".equals(username) ? "ADMIN" : "USER"), request);
    }

    private ResultActions token(String token, AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private AbstractMockHttpServletRequestBuilder<?> json(AbstractMockHttpServletRequestBuilder<?> request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private ResultMatcher message(String message) {
        return jsonPath("$.message").value(message);
    }

}
