package hr.tvz.salon;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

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
