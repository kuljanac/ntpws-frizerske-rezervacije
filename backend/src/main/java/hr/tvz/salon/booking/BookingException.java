package hr.tvz.salon.booking;

import org.springframework.http.HttpStatus;

/**
 * Očekivana poslovna pogreška: nosi HTTP status i ključ poruke iz tablice {@code site_text}
 * (npr. {@code error.odabrani_termin_je_zauzet}). Bacaju je servisi i kontroleri, a
 * {@link ApiErrorHandler} je pretvara u JSON odgovor s tim statusom i porukom iz baze.
 * Unatoč imenu, koristi se u cijeloj aplikaciji (računi, CMS, administracija), ne samo za rezervacije.
 */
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
