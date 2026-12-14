package hr.tvz.salon;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Javni endpoint {@code GET /api/site-text}: vraća sve tekstove sučelja iz tablice {@code site_text}
 * kao JSON objekt ključ → vrijednost, poredan po ključu. React ga učita jednom pri pokretanju
 * ({@code main.jsx}), pa natpisi i poruke žive u bazi, a ne u JavaScript kodu. Iz iste tablice
 * {@code ApiErrorHandler} čita poruke pogrešaka.
 */
@RestController
public class SiteTextController {
    private final JdbcTemplate jdbc;

    public SiteTextController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/site-text")
    public Map<String, String> siteText() {
        return jdbc.query("SELECT text_key, text_value FROM site_text ORDER BY text_key", result -> {
            Map<String, String> texts = new LinkedHashMap<>();
            while (result.next()) {
                texts.put(result.getString("text_key"), result.getString("text_value"));
            }
            return texts;
        });
    }
}
