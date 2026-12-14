package hr.tvz.salon.calendar;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * HTTP klijent za Google Calendar API v3 i OAuth 2.0 (Spring {@link RestClient}). Pristupni token dobiva
 * iz refresh tokena i pamti ga dok ne istekne. Događaj sadrži samo „Rezervacija #broj” i vrijeme, bez
 * imena, e-maila ili telefona klijenta. Svaka pogreška (HTTP status, istek vremena, neočekivan odgovor)
 * baca se dalje, a {@link CalendarSyncWorker} je bilježi i pokušava ponovno.
 */
class GoogleCalendarClient {
    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String EVENTS = "https://www.googleapis.com/calendar/v3/calendars/{calendarId}/events";
    private final RestClient http;
    private final Clock clock;
    private final ZoneId zone;
    private final String calendarId;
    private final String clientId;
    private final String clientSecret;
    private final String refreshToken;
    private String accessToken;
    private Instant refreshAt = Instant.MIN;

    GoogleCalendarClient(RestClient http, Clock clock, ZoneId zone, String calendarId,
                         String clientId, String clientSecret, String refreshToken) {
        this.http = http;
        this.clock = clock;
        this.zone = zone;
        this.calendarId = calendarId;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.refreshToken = refreshToken;
        if (calendarId.isBlank() || clientId.isBlank() || clientSecret.isBlank() || refreshToken.isBlank()) {
            throw new IllegalArgumentException("Postavi sve GOOGLE_CALENDAR_* OAuth varijable");
        }
    }

    // Aktivna rezervacija: kreiranje ili izmjena događaja; otkazana: brisanje. Na odgovor 401 (npr. opozvan
    // pristupni token) zapamćeni token proglašava se isteklim, pa sljedeći pokušaj prvo traži novi.
    /** Returns the event's Google Calendar link, or null after the event was removed. */
    String sync(long bookingId, String eventId, Instant start, Instant end, boolean active) {
        String token = bearer();
        try {
            if (active) {
                return upsert(bookingId, eventId, start, end, token);
            }
            remove(eventId, token);
            return null;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode() == HttpStatus.UNAUTHORIZED) {
                refreshAt = Instant.MIN;
            }
            throw ex;
        }
    }

    /**
     * Idempotentan upis događaja: prvo PUT na poznati ID (izmjena postojećeg događaja). Ako Google odgovori
     * 404 ili 410, događaj još ne postoji, pa se kreira POST-om s istim ID-om.
     */
    private String upsert(long bookingId, String eventId, Instant start, Instant end, String token) {
        var event = Map.of("id", eventId, "summary", "Rezervacija #" + bookingId,
            "start", calendarTime(start), "end", calendarTime(end));
        try {
            EventResult result = http.put().uri(EVENTS + "/{eventId}", calendarId, eventId)
                .headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON).body(event).retrieve().body(EventResult.class);
            return link(result, eventId);
        } catch (RestClientResponseException ex) {
            if (!missing(ex)) {
                throw ex;
            }
            EventResult result = http.post().uri(EVENTS, calendarId).headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON).body(event).retrieve().body(EventResult.class);
            return link(result, eventId);
        }
    }

    // Odgovor se prihvaća samo ako sadrži ID koji smo poslali; inače iznimka i zapis ostaje u redu.
    // Poveznica (htmlLink) zadržava se samo ako je https i ima najviše 500 znakova, kao i stupac u bazi.
    /** Validates the response and keeps only an https link, which the admin UI renders as an anchor. */
    private static String link(EventResult result, String expected) {
        if (result == null || !expected.equals(result.id())) {
            throw new IllegalStateException("Google Calendar nije vratio očekivani ID događaja");
        }
        String link = result.htmlLink();
        return link != null && link.startsWith("https://") && link.length() <= 500 ? link : null;
    }

    /** Brisanje događaja. Odgovor 404 ili 410 znači da događaja već nema, pa se to smatra uspjehom. */
    private void remove(String eventId, String token) {
        try {
            http.delete().uri(EVENTS + "/{eventId}", calendarId, eventId)
                .headers(headers -> headers.setBearerAuth(token)).retrieve().toBodilessEntity();
        } catch (RestClientResponseException ex) {
            if (!missing(ex)) {
                throw ex;
            }
        }
    }

    private static boolean missing(RestClientResponseException ex) {
        return ex.getStatusCode() == HttpStatus.NOT_FOUND || ex.getStatusCode() == HttpStatus.GONE;
    }

    private Map<String, String> calendarTime(Instant value) {
        return Map.of("dateTime", DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(value.atZone(zone)),
            "timeZone", zone.getId());
    }

    /**
     * Vraća važeći OAuth pristupni token. Novi traži od {@code oauth2.googleapis.com/token}
     * ({@code grant_type=refresh_token}) tek kad zapamćeni istječe; zamjena počinje 30 s prije isteka.
     * Odgovor bez tokena ili trajanja smatra se pogreškom.
     */
    private String bearer() {
        Instant now = clock.instant();
        if (!now.isBefore(refreshAt)) {
            var form = new LinkedMultiValueMap<String, String>();
            form.add("client_id", clientId);
            form.add("client_secret", clientSecret);
            form.add("refresh_token", refreshToken);
            form.add("grant_type", "refresh_token");
            Token response = http.post().uri(TOKEN_URL).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form).retrieve().body(Token.class);
            if (response == null || response.value() == null || response.value().isBlank() || response.lifetime() < 1) {
                throw new IllegalStateException("Google OAuth odgovor nema valjan pristupni token");
            }
            accessToken = response.value();
            refreshAt = now.plusSeconds(Math.max(1, response.lifetime() - 30));
        }
        return accessToken;
    }

    private record Token(@JsonProperty("access_token") String value,
                         @JsonProperty("expires_in") long lifetime) {}
    private record EventResult(String id, String htmlLink) {}
}
