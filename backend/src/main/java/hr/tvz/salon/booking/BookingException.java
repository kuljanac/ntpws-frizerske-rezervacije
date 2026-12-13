package hr.tvz.salon.booking;

import org.springframework.http.HttpStatus;

public class BookingException extends RuntimeException {
    private final HttpStatus status;

    public BookingException(HttpStatus status, String messageKey) {
        super(messageKey);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
