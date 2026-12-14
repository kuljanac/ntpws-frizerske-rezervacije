package hr.tvz.salon;

import java.time.Clock;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/**
 * Ulazna točka Spring Boot aplikacije. Pokretanje podiže ugrađeni web poslužitelj, izvodi Flyway
 * migracije nad PostgreSQL bazom, uključuje Spring Security i registrira sve komponente iz paketa
 * {@code hr.tvz.salon} (kontrolere, servise, filtre i pozadinskog radnika za Google Calendar).
 */
@SpringBootApplication
public class BookingApplication {
    public static void main(String[] args) {
        SpringApplication.run(BookingApplication.class, args);
    }

    /**
     * Zajednički sat u UTC-u. Servisi za rezervacije i kalendar dobivaju ga injekcijom umjesto da sami
     * čitaju trenutno vrijeme, pa testovi mogu podmetnuti fiksno vrijeme ({@code Clock.fixed}).
     */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
