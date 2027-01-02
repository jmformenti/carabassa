package org.atypical.carabassa.restapi.controller.advice;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

import org.atypical.carabassa.core.exception.DatasetBusyException;
import org.atypical.carabassa.core.exception.EntityExistsException;
import org.atypical.carabassa.core.exception.EntityNotFoundException;
import org.atypical.carabassa.core.exception.OperationNotAllowedException;
import org.springframework.context.MessageSource;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.util.DisconnectedClientHelper;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.exc.InvalidFormatException;

/** Answers every error of the API with the JSON that its clients read. */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @Override
    public void setMessageSource(MessageSource messageSource) {
        // Spring would look for its own messages there, and the application gives the code of the ones it does not have
    }

    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<Object> handleNotFound(EntityNotFoundException ex, WebRequest request) {
        return answer(ex, HttpStatus.NOT_FOUND, ex.getMessage(), request);
    }

    @ExceptionHandler({ EntityExistsException.class, OperationNotAllowedException.class })
    public ResponseEntity<Object> handleConflict(RuntimeException ex, WebRequest request) {
        return answer(ex, HttpStatus.CONFLICT, ex.getMessage(), request);
    }

    /** Not 409: the web takes a 409 of an upload as a photo that is already there. */
    @ExceptionHandler(DatasetBusyException.class)
    public ResponseEntity<Object> handleBusy(DatasetBusyException ex, WebRequest request) {
        return answer(ex, HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(), request);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Object> handleDataConflict(DataIntegrityViolationException ex, WebRequest request) {
        logger.warn("Conflict with existing data", ex);
        return answer(ex, HttpStatus.CONFLICT, "The request conflicts with existing data", request);
    }

    @ExceptionHandler({ IllegalArgumentException.class, PropertyReferenceException.class })
    public ResponseEntity<Object> handleInvalid(RuntimeException ex, WebRequest request) {
        return answer(ex, HttpStatus.BAD_REQUEST, ex.getMessage(), request);
    }

    /** An IllegalArgumentException thrown inside a repository, such as the one of a wrong search, arrives like this. */
    @ExceptionHandler(InvalidDataAccessApiUsageException.class)
    public ResponseEntity<Object> handleInvalidData(InvalidDataAccessApiUsageException ex, WebRequest request) {
        boolean ours = ex.getCause() instanceof IllegalArgumentException cause && cause.getCause() == null;
        return answer(ex, HttpStatus.BAD_REQUEST, ours ? ex.getCause().getMessage() : "Invalid request", request);
    }

    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<Object> handleInvalidUpload(MultipartException ex, WebRequest request) {
        Throwable cause = NestedExceptionUtils.getMostSpecificCause(ex);
        // Tomcat has its own exceptions for what it does not understand. An exception of Java is a client that goes away,
        // or a file that the server cannot save, for example because its disk is full.
        boolean ours = cause.getClass().getPackageName().startsWith("java.")
                && !DisconnectedClientHelper.isClientDisconnectedException(ex);
        return ours ? handleUnexpected(ex, request) : answer(ex, HttpStatus.BAD_REQUEST, cause.getMessage(), request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Object> handleAccessDenied(AccessDeniedException ex, WebRequest request) {
        return answer(ex, HttpStatus.FORBIDDEN, ex.getMessage(), request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleUnexpected(Exception ex, WebRequest request) {
        return answer(ex, HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected error", request);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .sorted().collect(Collectors.joining(", "));
        return answer(ex, status, message, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        if (ex.getCause() instanceof InvalidFormatException cause) {
            String field = cause.getPath().stream()
                    .map(JacksonException.Reference::getPropertyName).collect(Collectors.joining("."));
            return answer(ex, status, field + ": Invalid value " + cause.getValue(), request);
        }
        return super.handleHttpMessageNotReadable(ex, headers, status, request);
    }

    private ResponseEntity<Object> answer(Exception ex, HttpStatusCode status, String message, WebRequest request) {
        return handleExceptionInternal(ex, ProblemDetail.forStatusAndDetail(status, message), new HttpHeaders(), status,
                request);
    }

    /** All the errors, also those of Spring, go through here. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        if (status.isSameCodeAs(HttpStatus.INTERNAL_SERVER_ERROR)) {
            logger.error("Unexpected error", ex);
        } else if (status.isSameCodeAs(HttpStatus.BAD_REQUEST)) {
            logger.warn("Invalid request to " + pathOf(request) + ": " + ex);
            logger.debug("Invalid request", ex);
        }
        return super.handleExceptionInternal(ex, body, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> createResponseEntity(Object body, HttpHeaders headers, HttpStatusCode status,
            WebRequest request) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("timestamp", new Date());
        error.put("status", status.value());
        error.put("error", HttpStatus.valueOf(status.value()).getReasonPhrase());
        error.put("message", ((ProblemDetail) body).getDetail());
        error.put("path", pathOf(request));
        // a copy, because Spring may give read-only headers. Always JSON, also when an image was asked for.
        HttpHeaders jsonHeaders = HttpHeaders.copyOf(headers);
        jsonHeaders.setContentType(MediaType.APPLICATION_JSON);
        return new ResponseEntity<>(error, jsonHeaders, status);
    }

    private String pathOf(WebRequest request) {
        return ((ServletWebRequest) request).getRequest().getRequestURI();
    }

}
