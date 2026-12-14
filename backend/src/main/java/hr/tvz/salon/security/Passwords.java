package hr.tvz.salon.security;

import hr.tvz.salon.booking.BookingException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;

// Pravila lozinke na jednom mjestu (registracija, promjena lozinke, AdminBootstrap): najmanje 12 znakova
// i najviše 72 bajta, jer BCrypt ostatak dulje lozinke ne bi ni pročitao.
/** BCrypt reads at most 72 bytes; longer passwords are rejected instead of silently truncated. */
final class Passwords {
    static final int MIN_LENGTH = 12;
    static final int MAX_BYTES = 72;

    private Passwords() {}

    /** Duljina se mjeri u bajtovima UTF-8, a ne u znakovima: npr. slovo „č” zauzima dva bajta. */
    static boolean fitsBcrypt(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length <= MAX_BYTES;
    }

    static void requireValid(String password) {
        if (password.isBlank() || password.length() < MIN_LENGTH || !fitsBcrypt(password)) {
            throw new BookingException(HttpStatus.BAD_REQUEST, "error.lozinka_nije_valjana");
        }
    }
}
