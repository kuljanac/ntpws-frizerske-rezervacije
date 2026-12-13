package hr.tvz.salon.cms;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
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
        var editor = account("ADMIN");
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
    void editorsCanChangeOnlyOwnedArticlesAndCannotManageCategoriesOrPublish() throws Exception {
        var admin = account("ADMIN");
        var owner = account("EDITOR");
        var other = account("EDITOR");
        long category = createCategory(admin, UUID.randomUUID().toString());
        var input = json.writeValueAsString(Map.of("categoryId", category, "title", "Nacrt",
            "summary", "Sažetak", "body", "Tekst"));
        long id = createArticle(owner, input);
        String path = "/api/cms/articles/" + id;
        mvc.perform(get("/api/cms/categories").with(other)).andExpect(status().isOk());
        mvc.perform(post("/api/cms/categories").with(owner).contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"Nova\"}")).andExpect(status().isForbidden());
        mvc.perform(get("/api/cms/articles").with(other).param("categoryId", Long.toString(category)))
            .andExpect(jsonPath("$.items.length()").value(0));
        mvc.perform(get(path).with(other)).andExpect(status().isNotFound());
        mvc.perform(put(path).with(other).contentType(MediaType.APPLICATION_JSON).content(input))
            .andExpect(status().isNotFound());
        mvc.perform(put(path).with(owner).contentType(MediaType.APPLICATION_JSON).content(input))
            .andExpect(status().isNoContent());
        mvc.perform(put(path + "/publication").with(owner).contentType(MediaType.APPLICATION_JSON)
            .content("{\"published\":true}")).andExpect(status().isForbidden());
        mvc.perform(delete(path).with(owner)).andExpect(status().isForbidden());
        mvc.perform(get(path).with(admin)).andExpect(status().isOk());
        mvc.perform(put(path).with(admin).contentType(MediaType.APPLICATION_JSON).content(input))
            .andExpect(status().isNoContent());
    }

    @Test
    void publicationExposesSanitizedTextAndOnlyPublishedImages() throws Exception {
        var admin = account("ADMIN");
        var owner = account("EDITOR");
        var other = account("EDITOR");
        mvc.perform(put("/api/auth/me").with(owner).contentType(MediaType.APPLICATION_JSON)
            .content("{\"displayName\":\"Ana Urednica\",\"role\":\"ADMIN\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("EDITOR"));
        long category = createCategory(admin, UUID.randomUUID().toString());
        long id = createArticle(owner, json.writeValueAsString(Map.of("categoryId", category, "title", "Oblikovanje",
            "summary", "Sažetak", "body", "Tekst", "bodyHtml", "<p><strong class=\"ukras\">Podebljano</strong></p><iframe></iframe>")));
        String path = "/api/cms/articles/" + id + "/image";
        String publicPath = "/api/news/" + id;

        mvc.perform(multipart(HttpMethod.PUT, path).file(png(2)).param("altText", "Opis").with(other))
            .andExpect(status().isNotFound());
        mvc.perform(multipart(HttpMethod.PUT, path).file("file", "Tekst".getBytes(java.nio.charset.StandardCharsets.UTF_8))
            .param("altText", "Opis").with(owner)).andExpect(status().isUnsupportedMediaType());
        mvc.perform(multipart(HttpMethod.PUT, path).file(new MockMultipartFile("file", "velika.png", "image/png",
            new byte[2 * 1024 * 1024 + 1])).param("altText", "Opis").with(owner))
            .andExpect(status().isPayloadTooLarge());
        mvc.perform(multipart(HttpMethod.PUT, path).file(png(2)).param("altText", "Prva slika").with(owner))
            .andExpect(status().isNoContent());
        mvc.perform(get(path).with(owner)).andExpect(status().isOk());
        mvc.perform(get(path).with(other)).andExpect(status().isNotFound());
        mvc.perform(delete(path).with(other)).andExpect(status().isNotFound());
        mvc.perform(get(publicPath + "/image")).andExpect(status().isNotFound());

        setPublication(admin, id, true);
        mvc.perform(get(publicPath))
            .andExpect(jsonPath("$.author").value("Ana Urednica"))
            .andExpect(jsonPath("$.createdAt").isNotEmpty()).andExpect(jsonPath("$.updatedAt").isNotEmpty())
            .andExpect(jsonPath("$.body").value("Podebljano"))
            .andExpect(jsonPath("$.bodyHtml").value("<p><strong>Podebljano</strong></p>"))
            .andExpect(jsonPath("$.imageAlt").value("Prva slika"));
        mvc.perform(get(publicPath + "/image")).andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.IMAGE_PNG)).andExpect(header().string("Cache-Control", "no-store"));

        mvc.perform(multipart(HttpMethod.PUT, path).file(png(3)).param("altText", "Zamjena").with(admin))
            .andExpect(status().isNoContent());
        var replaced = mvc.perform(get(publicPath + "/image")).andReturn().getResponse().getContentAsByteArray();
        org.junit.jupiter.api.Assertions.assertEquals(3, ImageIO.read(new java.io.ByteArrayInputStream(replaced)).getWidth());
        mvc.perform(get(publicPath)).andExpect(jsonPath("$.imageAlt").value("Zamjena"));
        setPublication(admin, id, false);
        mvc.perform(get(publicPath + "/image")).andExpect(status().isNotFound());
        mvc.perform(delete(path).with(owner)).andExpect(status().isNoContent());
        mvc.perform(get(path).with(owner)).andExpect(status().isNotFound());
    }

    @Test
    void profileRequiresAuthenticationAndValidDisplayName() throws Exception {
        mvc.perform(put("/api/auth/me").contentType(MediaType.APPLICATION_JSON).content("{\"displayName\":\"Ana\"}"))
            .andExpect(status().isForbidden());
        mvc.perform(put("/api/auth/me").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"displayName\":\"Ana\"}")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/auth/me").with(account("CUSTOMER")).contentType(MediaType.APPLICATION_JSON)
            .content("{\"displayName\":\"  \"}")).andExpect(status().isBadRequest());
    }

    private long createArticle(RequestPostProcessor actor, String input) throws Exception {
        return idFrom(mvc.perform(post("/api/cms/articles").with(actor).contentType(MediaType.APPLICATION_JSON)
            .content(input)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    private static MockMultipartFile png(int width) throws Exception {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, 2, BufferedImage.TYPE_INT_RGB), "png", bytes);
        return new MockMultipartFile("file", "test.png", "image/png", bytes.toByteArray());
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
        mvc.perform(get("/api/news").param("categoryId", String.valueOf(category)).param("size", "3"))
            .andExpect(jsonPath("$.items.length()").value(3)).andExpect(jsonPath("$.hasMore").value(true));
        mvc.perform(get("/api/news").param("page", "-1")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/news").param("size", "21")).andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.message").value("Neispravan zahtjev"));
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
