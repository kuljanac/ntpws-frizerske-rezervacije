package hr.tvz.salon.booking;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;

/**
 * Privatni token za upravljanje rezervacijom: 32 nasumična bajta iz {@link SecureRandom}, zapisana kao
 * Base64URL bez znaka {@code =}, što daje točno 43 znaka ({@link #FORMAT}). Klijent dobiva token u
 * poveznici, a baza čuva samo SHA-256 sažetak, pa ni uvid u bazu ne otkriva valjane poveznice.
 */
final class BookingToken {
    static final String FORMAT = "[A-Za-z0-9_-]{43}";
    private static final SecureRandom RANDOM = new SecureRandom();

    private BookingToken() {}

    static String generate() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * Sažetak tokena za spremanje i pretraživanje. Brzi SHA-256 bez soli ovdje je dovoljan jer token
     * ima 256 bita slučajnosti, pa ga nije moguće pogoditi kao što se pogađaju lozinke.
     */
    static byte[] hash(String token) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    static Instant earlier(Instant first, Instant second) {
        return first.isBefore(second) ? first : second;
    }
}
