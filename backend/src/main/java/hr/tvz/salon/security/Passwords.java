package hr.tvz.salon.security;

import hr.tvz.salon.booking.BookingException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;

/** BCrypt reads at most 72 bytes; longer passwords are rejected instead of silently truncated. */
final class Passwords {
    static final int MIN_LENGTH = 12;
    static final int MAX_BYTES = 72;

    private Passwords() {}

    static boolean fitsBcrypt(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length <= MAX_BYTES;
    }

    static void requireValid(String password) {
        if (password.isBlank() || password.length() < MIN_LENGTH || !fitsBcrypt(password)) {
            throw new BookingException(HttpStatus.BAD_REQUEST, "error.lozinka_nije_valjana");
        }
    }
}
