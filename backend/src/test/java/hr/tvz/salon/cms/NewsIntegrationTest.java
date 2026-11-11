package hr.tvz.salon.cms;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class NewsIntegrationTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired PasswordEncoder passwords;

    @Test
    void rolePermissionsAreEnforcedOnServer() throws Exception {
        mvc.perform(get("/api/cms/articles")).andExpect(status().isUnauthorized());
        for (String role : new String[] {"CUSTOMER", "EMPLOYEE"}) {
            mvc.perform(get("/api/cms/articles").with(account(role))).andExpect(status().isForbidden());
        }
        var editor = account("EDITOR");
        mvc.perform(get("/api/cms/articles").with(editor)).andExpect(status().isOk());
        mvc.perform(get("/api/admin/bookings").with(editor)).andExpect(status().isForbidden());
        mvc.perform(get("/api/cms/articles").with(account("ADMIN"))).andExpect(status().isOk());
    }

    @Test
    void draftPublicationSearchAndCategoryLifecycle() throws Exception {
        var editor = account("EDITOR");
        String suffix = UUID.randomUUID().toString();
        long category = createCategory(editor, "Kategorija " + suffix);
        mvc.perform(post("/api/cms/categories").with(editor).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("name", "kategorija " + suffix))))
            .andExpect(status().isConflict());
        mvc.perform(put("/api/cms/categories/" + category).with(editor).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("name", "Vijesti " + suffix))))
            .andExpect(status().isNoContent());

        String content = json.writeValueAsString(Map.of(
            "categoryId", category, "title", "Nova usluga", "summary", "Kratka vijest", "body", "Jedinstveni sadržaj " + suffix));
        long article = idFrom(mvc.perform(post("/api/cms/articles").with(editor)
            .contentType(MediaType.APPLICATION_JSON).content(content)).andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString());
        mvc.perform(get("/api/news/" + article)).andExpect(status().isNotFound());
        mvc.perform(get("/api/news").param("categoryId", String.valueOf(category)))
            .andExpect(jsonPath("$.items.length()").value(0));
        mvc.perform(get("/api/cms/articles").with(editor).param("published", "false")
            .param("categoryId", String.valueOf(category))).andExpect(jsonPath("$.items[0].id").value(article));
        mvc.perform(delete("/api/cms/categories/" + category).with(editor)).andExpect(status().isConflict());

        setPublication(editor, article, true);
        mvc.perform(get("/api/news/" + article)).andExpect(status().isOk())
            .andExpect(jsonPath("$.category.name").value("Vijesti " + suffix))
            .andExpect(jsonPath("$.body").value("Jedinstveni sadržaj " + suffix));
        mvc.perform(get("/api/news").param("q", suffix.toUpperCase(java.util.Locale.ROOT))
                .param("categoryId", String.valueOf(category)))
            .andExpect(jsonPath("$.items.length()").value(1))
            .andExpect(jsonPath("$.items[0].id").value(article))
            .andExpect(jsonPath("$.items[0].body").doesNotExist());

        setPublication(editor, article, false);
        mvc.perform(get("/api/news/" + article)).andExpect(status().isNotFound());
        mvc.perform(put("/api/cms/articles/" + article).with(editor).contentType(MediaType.APPLICATION_JSON)
            .content(content.replace("Nova usluga", "Promijenjen naslov"))).andExpect(status().isNoContent());
        mvc.perform(get("/api/cms/articles/" + article).with(editor))
            .andExpect(jsonPath("$.title").value("Promijenjen naslov"));
        mvc.perform(delete("/api/cms/articles/" + article).with(editor)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/cms/categories/" + category).with(editor)).andExpect(status().isNoContent());
    }

    @Test
    void publishedListingPaginatesWithoutLeakingDrafts() throws Exception {
        long category = jdbc.queryForObject("INSERT INTO news_categories (name) VALUES (?) RETURNING id",
            Long.class, UUID.randomUUID().toString());
        jdbc.update("""
            INSERT INTO news_articles (category_id, title, summary, body, published_at)
            SELECT ?, 'Vijest ' || n, 'Sažetak', 'Sadržaj', CASE WHEN n <= 21 THEN now() ELSE NULL END
            FROM generate_series(1, 22) n
            """, category);
        mvc.perform(get("/api/news").param("categoryId", String.valueOf(category)))
            .andExpect(jsonPath("$.items.length()").value(20)).andExpect(jsonPath("$.hasMore").value(true));
        mvc.perform(get("/api/news").param("categoryId", String.valueOf(category)).param("page", "1"))
            .andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.hasMore").value(false));
        mvc.perform(get("/api/news").param("page", "-1")).andExpect(status().isBadRequest());
    }

    private void setPublication(RequestPostProcessor editor, long article, boolean published) throws Exception {
        mvc.perform(put("/api/cms/articles/" + article + "/publication").with(editor)
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("published", published))))
            .andExpect(status().isNoContent());
    }

    private long createCategory(RequestPostProcessor editor, String name) throws Exception {
        return idFrom(mvc.perform(post("/api/cms/categories").with(editor).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("name", name)))).andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString());
    }

    private long idFrom(String body) throws Exception {
        return json.readTree(body).get("id").asLong();
    }

    private RequestPostProcessor account(String role) {
        String email = UUID.randomUUID() + "@example.test";
        String password = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO app_users (email, password_hash, role) VALUES (?, ?, ?)",
            email, passwords.encode(password), role);
        return httpBasic(email, password);
    }
}
