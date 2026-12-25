package org.paperlink.rcp.http;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Map;
import java.util.NoSuchElementException;

@RestControllerAdvice
public class ApiErrors {
    private static final Logger LOG = LoggerFactory.getLogger(ApiErrors.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Map<String,String>> api(ApiException e) { return error(e.status, e.getMessage()); }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String,String>> unknownTag() { return error(404, "Unknown tag"); }

    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<Map<String,String>> invalid(Exception e) {
        return error(400, e instanceof IllegalArgumentException ? e.getMessage() : "Invalid request");
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<Map<String,String>> missingPart(MissingServletRequestPartException e) {
        return error(422, "Missing multipart field: " + e.getRequestPartName());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String,String>> uploadTooLarge() { return error(413, "File too large"); }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Map<String,String>> missingResource() { return error(404, "Not found"); }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String,String>> failure(IllegalStateException e) {
        LOG.error("Request failed", e);
        return error(500, "Internal server error");
    }

    private static ResponseEntity<Map<String,String>> error(int status, String message) {
        return ResponseEntity.status(status).body(Map.of("detail", message == null ? "Invalid request" : message));
    }
}
