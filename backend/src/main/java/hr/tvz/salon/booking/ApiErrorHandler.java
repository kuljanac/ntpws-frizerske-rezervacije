package hr.tvz.salon.booking;

import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Every API error has the same JSON shape: {status, message, timestamp}. Messages come from
 * site_text, so a response never contains SQL, stack traces or internal paths.
 */
@RestControllerAdvice
public class ApiErrorHandler {
    private static final Logger LOG = LoggerFactory.getLogger(ApiErrorHandler.class);
    private final JdbcTemplate jdbc;

    public ApiErrorHandler(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @ExceptionHandler(BookingException.class)
    public ResponseEntity<ApiError> bookingError(BookingException ex) {
        return error(ex.getStatus(), ex.getMessage());
    }

    @ExceptionHandler({
        MethodArgumentNotValidException.class,
        HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class,
        HandlerMethodValidationException.class,
        ConstraintViolationException.class,
        MissingServletRequestPartException.class,
        ServletRequestBindingException.class
    })
    public ResponseEntity<ApiError> invalidRequest(Exception ex) {
        return error(HttpStatus.BAD_REQUEST, "error.neispravan_zahtjev");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiError> oversizedUpload() {
        return error(HttpStatus.PAYLOAD_TOO_LARGE, "error.slika_smije_imati_najvise_2_mb");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> notFound() {
        return error(HttpStatus.NOT_FOUND, "error.resurs_nije_pronaden");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiError> methodNotAllowed() {
        return error(HttpStatus.METHOD_NOT_ALLOWED, "error.metoda_nije_podrzana");
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiError> unsupportedMediaType() {
        return error(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "error.neispravan_format_zahtjeva");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> unexpected(Exception ex) {
        if (ex instanceof ErrorResponse response && response.getStatusCode().is4xxClientError()) {
            return error(HttpStatus.valueOf(response.getStatusCode().value()), "error.neispravan_zahtjev");
        }
        // Details go to the server log only; the client receives a generic message.
        LOG.error("Neočekivana pogreška pri obradi API zahtjeva", ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "error.dogodila_se_pogreska");
    }

    public ApiError body(HttpStatus status, String messageKey) {
        return new ApiError(status.value(), resolveMessage(messageKey), Instant.now());
    }

    private ResponseEntity<ApiError> error(HttpStatus status, String messageKey) {
        return ResponseEntity.status(status).body(body(status, messageKey));
    }

    private String resolveMessage(String messageKey) {
        try {
            return jdbc.queryForObject("SELECT text_value FROM site_text WHERE text_key = ?",
                String.class, messageKey);
        } catch (DataAccessException ex) {
            return null;
        }
    }

    public record ApiError(int status, String message, Instant timestamp) {}
}
