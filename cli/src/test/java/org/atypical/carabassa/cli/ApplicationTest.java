package org.atypical.carabassa.cli;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The whole CLI, against a small server that only accepts the token "right" for the datasets. */
@ExtendWith(OutputCaptureExtension.class)
class ApplicationTest {

    private static final String API_URL = "carabassa.api-url";
    private static final String TOKEN_VARIABLE = "CARABASSA_TOKEN";
    private static final int BIG_FILENAME_LENGTH = 1_000_000;

    private final List<String> authorizations = new CopyOnWriteArrayList<>();
    private HttpServer server;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/api/dataset", this::findDatasets);
        server.createContext("/api/dataset/name/photos", exchange -> answer(exchange, "{\"id\":1}"));
        server.createContext("/api/dataset/1/item", exchange -> answer(exchange,
                "{\"_embedded\":{\"itemRepresentationList\":[{\"id\":5,\"filename\":\"" + "a".repeat(BIG_FILENAME_LENGTH)
                        + "\",\"tags\":[{\"id\":10,\"name\":\"place\",\"value\":\"Roma\"}]}]},\"page\":{\"totalPages\":1}}"));
        server.start();
        System.setProperty(API_URL, "http://localhost:" + server.getAddress().getPort() + "/api/");
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
        System.clearProperty(API_URL);
        System.clearProperty(TOKEN_VARIABLE);
    }

    @Test
    void exitCodes(CapturedOutput output) {
        assertEquals(0, Application.run("--version"));
        assertEquals(0, Application.run());
        assertTrue(output.toString().contains("Usage: carabassa"), output.toString());
        assertEquals(2, Application.run("nothing"));
        assertEquals(2, Application.run("upload", "-d", "photos"));

        System.setProperty(TOKEN_VARIABLE, "wrong");
        assertEquals(1, Application.run("list"));
        assertTrue(output.toString().contains("401 Unauthorized"), output.toString());
        server.stop(0);
        assertEquals(1, Application.run("list"));
    }

    @Test
    void theTokenOfTheOptionWinsOverTheVariable() {
        System.setProperty(TOKEN_VARIABLE, "wrong");

        assertEquals(0, Application.run("--token", "right", "list"));
        assertEquals(0, Application.run("list", "--token=right"));
        assertEquals(1, Application.run("list"));

        assertEquals(List.of("Bearer right", "Bearer right", "Bearer wrong"), authorizations);
    }

    @Test
    void listTagsWithBigAnswerAndWithoutToken(CapturedOutput output) {
        assertEquals(0, Application.run("list-tags", "-d", "photos"));

        assertTrue(output.toString().contains("Roma"), output.toString());
        assertTrue(output.toString().contains("1 tags in 1 items."), output.toString());
        // two requests, only one warning
        assertEquals(2, output.toString().split("No token provided", -1).length);
    }

    private void findDatasets(HttpExchange exchange) throws IOException {
        String authorization = exchange.getRequestHeaders().getFirst("Authorization");
        authorizations.add(authorization);
        if ("Bearer right".equals(authorization)) {
            answer(exchange, "{\"page\":{\"totalPages\":0}}");
        } else {
            exchange.sendResponseHeaders(401, -1);
            exchange.close();
        }
    }

    private void answer(HttpExchange exchange, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

}
