package org.atypical.carabassa.web;

import static org.hamcrest.Matchers.containsStringIgnoringCase;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.atypical.carabassa.security.service.JwtService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

@SpringBootTest(properties = {
        "carabassa.auth.enabled=true",
        "carabassa.auth.jwt.secret=accountITSecretOnlyForTestsThatIsLongEnoughForHmacSha256",
        "spring.datasource.url=jdbc:h2:mem:account;DB_CLOSE_ON_EXIT=FALSE",
        // with this level, Spring writes every request in the log
        "logging.level.org.springframework.web.servlet.mvc.method.annotation.RequestResponseBodyMethodProcessor=TRACE"
})
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
public class AccountIT {

    private static final String USERS_URL = "/api/auth/users";
    private static final String WRONG_LOGIN = "Invalid username or password";
    private static final String DISABLED_ACCOUNT = "Account is disabled. Please contact an administrator.";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JwtService jwtService;

    @AfterEach
    public void deleteUsers() throws Exception {
        List<Integer> ids = JsonPath.read(findUsers(), "$[?(@.username != 'admin')].id");
        for (Integer id : ids) {
            send(delete(USERS_URL + "/" + id), "admin").andExpect(status().isNoContent());
        }
    }

    @Test
    public void login() throws Exception {
        createUser("anna", "user", "photos");

        String answer = login("anna", "secret").andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("anna"))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.defaultDataset").value("photos"))
                .andExpect(jsonPath("$.length()").value(4))
                .andReturn().getResponse().getContentAsString();

        mvc.perform(get("/api/dataset").header(HttpHeaders.AUTHORIZATION, "Bearer " + JsonPath.read(answer, "$.token")))
                .andExpect(status().isOk());
    }

    @Test
    public void wrongLogin() throws Exception {
        createUser("anna", "USER", null);

        login("anna", "wrong").andExpect(status().isUnauthorized()).andExpect(message(WRONG_LOGIN));
        login("nobody", "secret").andExpect(status().isUnauthorized()).andExpect(message(WRONG_LOGIN));
        login("", "secret").andExpect(status().isBadRequest()).andExpect(message("username: must not be blank"));
    }

    @Test
    public void threeWrongLoginsDisableTheAccount() throws Exception {
        Integer id = createUser("anna", "USER", null);

        for (int i = 0; i < 3; i++) {
            login("anna", "wrong").andExpect(status().isUnauthorized()).andExpect(message(WRONG_LOGIN));
        }

        login("anna", "secret").andExpect(status().isUnauthorized()).andExpect(message(DISABLED_ACCOUNT));
        send(get(USERS_URL), "admin").andExpect(jsonPath("$[?(@.id == " + id + ")].enabled").value(false));
    }

    @Test
    public void rightLoginForgetsTheWrongOnes() throws Exception {
        createUser("anna", "USER", null);

        for (int i = 0; i < 3; i++) {
            login("anna", "wrong").andExpect(status().isUnauthorized());
            login("anna", "wrong").andExpect(status().isUnauthorized());
            login("anna", "secret").andExpect(status().isOk());
        }
    }

    @Test
    public void createAndFindUsers() throws Exception {
        send(post(USERS_URL), "admin", user("anna", "secret", "user", true, "photos")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.username").value("anna"))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.defaultDataset").value("photos"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(withoutPassword());
        send(post(USERS_URL), "admin", user("berta", "secret", "ADMIN", false, " ")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.defaultDataset").value(nullValue()));

        send(get(USERS_URL), "admin").andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[*].username").value(hasItem("anna")))
                .andExpect(jsonPath("$[*].username").value(hasItem("berta")))
                .andExpect(withoutPassword());
        login("anna", "secret").andExpect(status().isOk());
        login("berta", "secret").andExpect(status().isUnauthorized()).andExpect(message(DISABLED_ACCOUNT));
    }

    @Test
    public void createWrongUser() throws Exception {
        createUser("anna", "USER", null);

        send(post(USERS_URL), "admin", user("anna", "secret", "USER", true, null)).andExpect(status().isConflict())
                .andExpect(message("Username already exists: anna"));
        send(post(USERS_URL), "admin", user("berta", null, "USER", true, null)).andExpect(status().isBadRequest())
                .andExpect(message("Password is required"));
        send(post(USERS_URL), "admin", user("berta", " ", "USER", true, null)).andExpect(status().isBadRequest())
                .andExpect(message("Password is required"));
        send(post(USERS_URL), "admin", user(" ", "secret", " ", true, null)).andExpect(status().isBadRequest())
                .andExpect(message("role: must not be blank, username: must not be blank"));
    }

    @Test
    public void changeUser() throws Exception {
        Integer id = createUser("anna", "USER", "photos");

        // without password nor default dataset, they do not change
        send(put(USERS_URL + "/" + id), "admin", user("anna", null, "admin", true, null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.defaultDataset").value("photos"))
                .andExpect(withoutPassword());
        login("anna", "secret").andExpect(status().isOk());

        send(put(USERS_URL + "/" + id), "admin", user("berta", "other", "USER", true, "")).andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("berta"))
                .andExpect(jsonPath("$.defaultDataset").value(nullValue()));
        login("anna", "secret").andExpect(status().isUnauthorized());
        login("berta", "secret").andExpect(status().isUnauthorized());
        login("berta", "other").andExpect(status().isOk());
    }

    @Test
    public void deleteUser() throws Exception {
        Integer id = createUser("anna", "USER", null);

        send(delete(USERS_URL + "/" + id), "admin").andExpect(status().isNoContent());

        login("anna", "secret").andExpect(status().isUnauthorized()).andExpect(message(WRONG_LOGIN));
        send(delete(USERS_URL + "/" + id), "admin").andExpect(status().isNotFound())
                .andExpect(message("User id=" + id + " not found"));
        send(put(USERS_URL + "/" + id), "admin", user("anna", null, "USER", true, null)).andExpect(status().isNotFound())
                .andExpect(message("User id=" + id + " not found"));
    }

    @Test
    public void changeToTheNameOfAnotherUser() throws Exception {
        createUser("anna", "USER", null);
        Integer id = createUser("berta", "USER", null);

        send(put(USERS_URL + "/" + id), "admin", user("anna", "other", "ADMIN", true, null))
                .andExpect(status().isConflict()).andExpect(message("Username already exists: anna"));

        send(get(USERS_URL), "admin").andExpect(jsonPath("$[?(@.id == " + id + ")].username").value("berta"))
                .andExpect(jsonPath("$[?(@.id == " + id + ")].role").value("USER"));
        login("berta", "secret").andExpect(status().isOk());
    }

    @Test
    public void firstAdministratorCannotBeDeleted() throws Exception {
        createUser("anna", "ADMIN", null);

        send(delete(USERS_URL + "/" + findId("admin")), "anna").andExpect(status().isConflict())
                .andExpect(message("Cannot delete the bootstrap admin user"));

        login("admin", "changeme").andExpect(status().isOk());
    }

    @Test
    public void lastActiveAdministrator() throws Exception {
        Integer id = createUser("anna", "ADMIN", null);
        Integer adminId = findId("admin");
        send(put(USERS_URL + "/" + adminId), "anna", user("admin", null, "ADMIN", false, null)).andExpect(status().isOk());

        send(put(USERS_URL + "/" + id), "anna", user("anna", null, "ADMIN", false, null)).andExpect(status().isConflict())
                .andExpect(message("Cannot remove the last ADMIN user"));
        send(put(USERS_URL + "/" + id), "anna", user("anna", null, "USER", true, null)).andExpect(status().isConflict())
                .andExpect(message("Cannot remove the last ADMIN user"));
        send(delete(USERS_URL + "/" + id), "anna").andExpect(status().isConflict())
                .andExpect(message("Cannot delete the last ADMIN user"));

        send(put(USERS_URL + "/" + adminId), "anna", user("admin", null, "ADMIN", true, null)).andExpect(status().isOk());
    }

    @Test
    public void changeOwnPassword() throws Exception {
        createUser("anna", "USER", null);

        send(put("/api/auth/me/password"), "anna", "{\"password\":\"other\"}").andExpect(status().isNoContent());
        send(put("/api/auth/me/password"), "anna", "{\"password\":\" \"}").andExpect(status().isBadRequest())
                .andExpect(message("Password is required"));
        send(put("/api/auth/me/password"), "anna", "{}").andExpect(status().isBadRequest())
                .andExpect(message("Password is required"));

        login("anna", "secret").andExpect(status().isUnauthorized());
        login("anna", "other").andExpect(status().isOk());
    }

    @Test
    public void passwordsAreNotInTheLog(CapturedOutput output) throws Exception {
        Integer id = createUser("anna", "USER", null);
        login("anna", "secret").andExpect(status().isOk());
        send(put(USERS_URL + "/" + id), "admin", user("anna", "second-one", "USER", true, null)).andExpect(status().isOk());
        send(put("/api/auth/me/password"), "anna", "{\"password\":\"third-one\"}").andExpect(status().isNoContent());

        for (String password : List.of("secret", "second-one", "third-one")) {
            assertFalse(output.getAll().contains(password), password + " is in the log");
        }
    }

    @Test
    public void chooseDefaultDatasetAndRefresh() throws Exception {
        Integer id = createUser("anna", "USER", null);

        send(put("/api/auth/me/default-dataset"), "anna", "{\"defaultDataset\":\"photos\"}")
                .andExpect(status().isNoContent());
        send(post("/api/auth/refresh"), "anna").andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.username").value("anna"))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.defaultDataset").value("photos"));

        send(put("/api/auth/me/default-dataset"), "anna", "{\"defaultDataset\":\"\"}").andExpect(status().isNoContent());
        send(post("/api/auth/refresh"), "anna").andExpect(jsonPath("$.defaultDataset").value(nullValue()));

        send(put(USERS_URL + "/" + id), "admin", user("anna", null, "USER", false, null)).andExpect(status().isOk());
        send(post("/api/auth/refresh"), "anna").andExpect(status().isUnauthorized());
    }

    @Test
    public void onlyAnAdministratorManagesTheUsers() throws Exception {
        Integer id = createUser("anna", "USER", null);

        send(get(USERS_URL), "anna").andExpect(status().isForbidden());
        send(post(USERS_URL), "anna", user("berta", "secret", "USER", true, null)).andExpect(status().isForbidden());
        send(put(USERS_URL + "/" + id), "anna", user("anna", null, "ADMIN", true, null)).andExpect(status().isForbidden());
        send(delete(USERS_URL + "/" + id), "anna").andExpect(status().isForbidden());

        send(get(USERS_URL), "admin").andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[?(@.username == 'anna')].role").value("USER"));
    }

    private ResultActions login(String username, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password)));
    }

    private Integer createUser(String username, String role, String defaultDataset) throws Exception {
        return JsonPath.read(send(post(USERS_URL), "admin", user(username, "secret", role, true, defaultDataset))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private String user(String username, String password, String role, boolean enabled, String defaultDataset) {
        return "{\"username\":%s,\"password\":%s,\"role\":%s,\"enabled\":%s,\"defaultDataset\":%s}"
                .formatted(quote(username), quote(password), quote(role), enabled, quote(defaultDataset));
    }

    private String quote(String value) {
        return value == null ? null : "\"" + value + "\"";
    }

    private Integer findId(String username) throws Exception {
        List<Integer> ids = JsonPath.read(findUsers(), "$[?(@.username == '" + username + "')].id");
        return ids.get(0);
    }

    private String findUsers() throws Exception {
        return send(get(USERS_URL), "admin").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String username, String body) throws Exception {
        return send(request.contentType(MediaType.APPLICATION_JSON).content(body), username);
    }

    // The role of the token does not count: the server looks at the one that the account has now
    private ResultActions send(MockHttpServletRequestBuilder request, String username) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION,
                "Bearer " + jwtService.generateToken(username, "admin".equals(username) ? "ADMIN" : "USER")));
    }

    private ResultMatcher message(String message) {
        return jsonPath("$.message").value(message);
    }

    private ResultMatcher withoutPassword() {
        return content().string(not(containsStringIgnoringCase("password")));
    }

}
