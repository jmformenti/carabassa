package org.atypical.carabassa.restapi.controller.advice;

import java.io.EOFException;
import java.io.IOException;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.multipart.MultipartException;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void uploadThatIsNotAnUpload() {
        checkInvalidUpload(new MultipartException("Current request is not a multipart request"), 400,
                "Current request is not a multipart request");
    }

    @Test
    void uploadOfAClientThatGoesAway() {
        checkInvalidUpload(new MultipartException("Failed to parse", new EOFException("Unexpected EOF")), 400,
                "Unexpected EOF");
    }

    @Test
    void uploadThatTheServerCannotSave() {
        checkInvalidUpload(new MultipartException("Failed to parse", new IOException("No space left on device")), 500,
                "Unexpected error");
    }

    private void checkInvalidUpload(MultipartException exception, int status, String message) {
        ResponseEntity<Object> response = handler.handleInvalidUpload(exception,
                new ServletWebRequest(new MockHttpServletRequest("POST", "/api/dataset/1/item")));

        assertThat(response.getStatusCode().value()).isEqualTo(status);
        assertThat((Map<?, ?>) response.getBody()).extracting("message").isEqualTo(message);
    }

}
