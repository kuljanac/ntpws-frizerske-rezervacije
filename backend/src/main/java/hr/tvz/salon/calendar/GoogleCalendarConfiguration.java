package hr.tvz.salon.calendar;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "salon.google-calendar.enabled", havingValue = "true")
class GoogleCalendarConfiguration {
    @Bean
    CalendarSyncWorker calendarSyncWorker(JdbcTemplate jdbc, PlatformTransactionManager transactions,
                                          RestClient.Builder client, Clock clock,
                                          @Value("${salon.time-zone}") String zone,
                                          @Value("${salon.google-calendar.calendar-id}") String calendarId,
                                          @Value("${salon.google-calendar.client-id}") String clientId,
                                          @Value("${salon.google-calendar.client-secret}") String secret,
                                          @Value("${salon.google-calendar.refresh-token}") String refreshToken) {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3)).build());
        factory.setReadTimeout(Duration.ofSeconds(4));
        var calendar = new GoogleCalendarClient(client.requestFactory(factory).build(), clock, ZoneId.of(zone),
            calendarId, clientId, secret, refreshToken);
        return new CalendarSyncWorker(jdbc, new TransactionTemplate(transactions), calendar);
    }
}
