package hr.tvz.salon.cms;

import hr.tvz.salon.booking.BookingException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Vijesti i kategorije: SQL upiti za javni dio ({@link PublicNewsController}) i CMS ({@link CmsController}),
 * sanitizacija HTML-a iz uređivača i spremanje slika. Koristi {@link NamedParameterJdbcTemplate} s
 * imenovanim parametrima ({@code :ime}). Parametar {@code owner} je e-mail urednika, koji vidi i mijenja
 * samo svoje vijesti, ili {@code null} za administratora, koji vidi sve. Tuđa vijest za urednika izgleda
 * kao nepostojeća (404), pa se ne otkriva ni da postoji.
 */
@Service
class NewsService {
    private static final int PAGE_SIZE = 20;
    // Dopuštene su samo ove oznake i to bez ijednog atributa; sve ostalo (npr. script, img, a, style,
    // onclick) jsoup uklanja prije spremanja.
    private static final Safelist ARTICLE_TAGS = new Safelist()
        .addTags("p", "br", "div", "b", "strong", "i", "em", "ul", "ol", "li", "h2", "h3", "blockquote");
    // Uvjet vlasništva koji se dodaje upitima: s owner = null nema ograničenja, inače samo vijesti tog autora.
    private static final String OWNED = """
        AND (CAST(:owner AS text) IS NULL OR a.author_id =
            (SELECT id FROM app_users WHERE lower(email) = lower(:owner)))
        """;
    private static final String FROM_ARTICLES = """
        FROM news_articles a JOIN news_categories c ON c.id = a.category_id
        LEFT JOIN app_users u ON u.id = a.author_id
        """;
    private static final String CARD_COLUMNS = """
        a.id, a.title, a.summary, a.created_at, a.updated_at, a.published_at,
        c.id AS category_id, c.name AS category_name,
        COALESCE(u.display_name, 'Uredništvo') AS author_name,
        EXISTS (SELECT 1 FROM news_images i WHERE i.article_id = a.id) AS has_image
        """;
    private final NamedParameterJdbcTemplate jdbc;

    NewsService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    List<Category> categories(boolean publicOnly) {
        String sql = "SELECT id, name FROM news_categories c";
        if (publicOnly) {
            sql += " WHERE EXISTS (SELECT 1 FROM news_articles WHERE category_id = c.id AND published_at IS NOT NULL)";
        }
        return jdbc.query(sql + " ORDER BY lower(name), id",
            (rs, row) -> new Category(rs.getLong("id"), rs.getString("name")));
    }

    Page articles(String query, Long categoryId, int page, Boolean published, String owner) {
        return articles(query, categoryId, page, PAGE_SIZE, published, owner);
    }

    /**
     * Popis vijesti s filtrima i straničenjem.
     * <ul>
     *   <li>{@code CAST(:x AS tip) IS NULL OR ...} isključuje filtar kad parametar nije zadan; CAST daje
     *       parametru tip jer PostgreSQL inače ne zna tip null vrijednosti.</li>
     *   <li>Pretraga koristi {@code strpos} nad malim slovima, pa {@code %} i {@code _} iz upita nemaju
     *       posebno značenje kao kod {@code LIKE}.</li>
     *   <li>Uz {@code published = true} redoslijed je po datumu objave, inače po zadnjoj izmjeni.</li>
     *   <li>Dohvaća se jedan redak više od veličine stranice: ako on postoji, {@code hasMore} je true,
     *       bez dodatnog {@code COUNT} upita.</li>
     * </ul>
     */
    Page articles(String query, Long categoryId, int page, int size, Boolean published, String owner) {
        String sql = "SELECT " + CARD_COLUMNS + FROM_ARTICLES + """
            WHERE (CAST(:category AS bigint) IS NULL OR a.category_id = :category)
              AND (CAST(:published AS boolean) IS NULL OR (a.published_at IS NOT NULL) = :published)
              AND (strpos(lower(a.title), lower(:query)) > 0 OR strpos(lower(a.summary), lower(:query)) > 0
                   OR strpos(lower(a.body), lower(:query)) > 0)
            """;
        sql += OWNED;
        sql += Boolean.TRUE.equals(published)
            ? " ORDER BY a.published_at DESC, a.id DESC"
            : " ORDER BY a.updated_at DESC, a.id DESC";
        sql += " LIMIT :limit OFFSET :offset";
        var args = new MapSqlParameterSource("query", query.strip())
            .addValue("category", categoryId).addValue("published", published).addValue("owner", owner)
            .addValue("limit", size + 1).addValue("offset", (long) page * size);
        List<Card> articles = jdbc.query(sql, args, (rs, row) -> card(rs));
        return new Page(articles.subList(0, Math.min(size, articles.size())), articles.size() > size);
    }

    /** Detalj vijesti. S {@code publicOnly = true} nacrt daje 404, kao i tuđa vijest za urednika. */
    Article article(long id, boolean publicOnly, String owner) {
        String sql = "SELECT " + CARD_COLUMNS + ", a.body, a.body_html, " +
            "(SELECT alt_text FROM news_images i WHERE i.article_id = a.id) AS image_alt " +
            FROM_ARTICLES + " WHERE a.id = :id " + OWNED;
        if (publicOnly) {
            sql += " AND a.published_at IS NOT NULL";
        }
        RowMapper<Article> mapper = (rs, row) -> {
            Card card = card(rs);
            return new Article(card.id(), card.title(), card.summary(), rs.getString("body"), rs.getString("body_html"),
                card.category(), card.author(), card.createdAt(), card.updatedAt(), card.publishedAt(),
                card.hasImage(), rs.getString("image_alt"));
        };
        return jdbc.query(sql, id(id).addValue("owner", owner), mapper).stream().findFirst()
            .orElseThrow(() -> new BookingException(HttpStatus.NOT_FOUND, "error.vijest_nije_pronadena"));
    }

    Created createCategory(String name) {
        try {
            return new Created(jdbc.queryForObject("INSERT INTO news_categories (name) VALUES (:name) RETURNING id",
                new MapSqlParameterSource("name", name.strip()), Long.class));
        } catch (DuplicateKeyException ex) {
            throw new BookingException(HttpStatus.CONFLICT, "error.kategorija_s_tim_nazivom_vec_postoji");
        }
    }

    void updateCategory(long id, String name) {
        try {
            requireUpdated(jdbc.update("UPDATE news_categories SET name = :name WHERE id = :id",
                id(id).addValue("name", name.strip())), "error.kategorija_nije_pronadena");
        } catch (DuplicateKeyException ex) {
            throw new BookingException(HttpStatus.CONFLICT, "error.kategorija_s_tim_nazivom_vec_postoji");
        }
    }

    /** Strani ključ iz {@code news_articles} ne da obrisati kategoriju koja ima vijesti; to postaje 409. */
    void deleteCategory(long id) {
        try {
            requireUpdated(jdbc.update("DELETE FROM news_categories WHERE id = :id", id(id)),
                "error.kategorija_nije_pronadena");
        } catch (DataIntegrityViolationException ex) {
            throw new BookingException(HttpStatus.CONFLICT, "error.kategorija_se_koristi_u_vijestima");
        }
    }

    /**
     * Nova vijest uvijek je nacrt ({@code published_at} ostaje prazan). Autor je prijavljeni korisnik:
     * {@code INSERT ... SELECT} uzima njegov ID iz {@code app_users} po e-mailu. Nepostojeća kategorija
     * (strani ključ) daje 404.
     */
    Created createArticle(ArticleInput input, String authorEmail) {
        try {
            return new Created(jdbc.queryForObject("""
                INSERT INTO news_articles (category_id, title, summary, body, body_html, author_id)
                SELECT :category, :title, :summary, :body, :html, id FROM app_users
                WHERE lower(email) = lower(:author) RETURNING id
                """, fields(input).addValue("author", authorEmail), Long.class));
        } catch (DataIntegrityViolationException ex) {
            throw new BookingException(HttpStatus.NOT_FOUND, "error.kategorija_nije_pronadena");
        }
    }

    void updateArticle(long id, ArticleInput input, String owner) {
        try {
            requireUpdated(jdbc.update("""
                UPDATE news_articles a SET category_id = :category, title = :title, summary = :summary,
                    body = :body, body_html = :html, updated_at = now()
                WHERE a.id = :id
                """ + OWNED, fields(input).addValue("id", id).addValue("owner", owner)), "error.vijest_nije_pronadena");
        } catch (DataIntegrityViolationException ex) {
            throw new BookingException(HttpStatus.NOT_FOUND, "error.kategorija_nije_pronadena");
        }
    }

    /**
     * Objava ili povlačenje (samo ADMIN). Objava postavlja {@code published_at} na sadašnji trenutak, a već
     * objavljena vijest zadržava svoj datum; povlačenje ga briše i vijest ponovno postaje nacrt.
     * {@code updated_at} mijenja se samo kad se stanje stvarno promijeni.
     */
    void setPublication(long id, boolean published) {
        requireUpdated(jdbc.update("""
            UPDATE news_articles
            SET published_at = CASE WHEN :published THEN COALESCE(published_at, now()) ELSE NULL END,
                updated_at = CASE WHEN :published <> (published_at IS NOT NULL) THEN now() ELSE updated_at END
            WHERE id = :id
            """, id(id).addValue("published", published)), "error.vijest_nije_pronadena");
    }

    void deleteArticle(long id) {
        requireUpdated(jdbc.update("DELETE FROM news_articles WHERE id = :id", id(id)), "error.vijest_nije_pronadena");
    }

    NewsImage image(long id, boolean publicOnly, String owner) {
        String sql = """
            SELECT i.media_type, i.image_data, i.alt_text FROM news_images i
            JOIN news_articles a ON a.id = i.article_id WHERE a.id = :id
            """ + OWNED;
        if (publicOnly) {
            sql += " AND a.published_at IS NOT NULL";
        }
        return jdbc.query(sql, id(id).addValue("owner", owner),
            (rs, row) -> new NewsImage(rs.getString(1), rs.getBytes(2), rs.getString(3)))
            .stream().findFirst().orElseThrow(() -> new BookingException(HttpStatus.NOT_FOUND, "error.slika_nije_pronadena"));
    }

    /**
     * U jednoj transakciji provjerava vlasništvo (i bilježi izmjenu vijesti) te sprema sliku. Vijest ima
     * najviše jednu sliku, pa nova zamjenjuje staru ({@code ON CONFLICT (article_id) DO UPDATE}).
     */
    @Transactional
    public void saveImage(long id, String owner, NewsImage image) {
        touchArticle(id, owner);
        jdbc.update("""
            INSERT INTO news_images (article_id, media_type, image_data, alt_text)
            VALUES (:id, :media, :data, :alt)
            ON CONFLICT (article_id) DO UPDATE SET media_type = EXCLUDED.media_type,
                image_data = EXCLUDED.image_data, alt_text = EXCLUDED.alt_text
            """, id(id).addValue("media", image.mediaType()).addValue("data", image.data()).addValue("alt", image.altText()));
    }

    @Transactional
    public void deleteImage(long id, String owner) {
        touchArticle(id, owner);
        jdbc.update("DELETE FROM news_images WHERE article_id = :id", id(id));
    }

    /** Osvježava {@code updated_at} vijesti; ako vijest ne postoji ili nije korisnikova, baca 404. */
    private void touchArticle(long id, String owner) {
        requireUpdated(jdbc.update("UPDATE news_articles a SET updated_at = now() WHERE a.id = :id " + OWNED,
            id(id).addValue("owner", owner)), "error.vijest_nije_pronadena");
    }

    private static MapSqlParameterSource id(long id) {
        return new MapSqlParameterSource("id", id);
    }

    /**
     * Priprema polja vijesti za upis. HTML iz uređivača čisti jsoup prema {@code ARTICLE_TAGS}, a običan
     * tekst ({@code body}, za pretragu i prikaz bez HTML-a) izvodi se iz već očišćenog HTML-a. Bez HTML-a
     * koristi se poslani običan tekst. Prazan tekst ili više od 20 000 znakova daje 400.
     */
    private static MapSqlParameterSource fields(ArticleInput input) {
        String html = input.bodyHtml() == null ? null : Jsoup.clean(input.bodyHtml(), ARTICLE_TAGS);
        String text = html == null ? input.body().strip() : Jsoup.parseBodyFragment(html).body().text().strip();
        if (text.isBlank() || text.length() > 20000 || (html != null && html.length() > 20000)) {
            throw new BookingException(HttpStatus.BAD_REQUEST, "error.tekst_vijesti_mora_imati_od_1_do_20_000_znakova");
        }
        return new MapSqlParameterSource("category", input.categoryId())
            .addValue("title", input.title().strip()).addValue("summary", input.summary().strip())
            .addValue("body", text).addValue("html", html);
    }

    private static Card card(ResultSet rs) throws SQLException {
        var published = rs.getObject("published_at", OffsetDateTime.class);
        return new Card(rs.getLong("id"), rs.getString("title"), rs.getString("summary"),
            new Category(rs.getLong("category_id"), rs.getString("category_name")),
            rs.getString("author_name"), rs.getObject("created_at", OffsetDateTime.class).toInstant(),
            rs.getObject("updated_at", OffsetDateTime.class).toInstant(),
            published == null ? null : published.toInstant(), rs.getBoolean("has_image"));
    }

    private static void requireUpdated(int rows, String messageKey) {
        if (rows == 0) {
            throw new BookingException(HttpStatus.NOT_FOUND, messageKey);
        }
    }

    // JSON oblici: kartica vijesti za popise (Card), detalj (Article), stranica popisa (Page) i ulaz iz CMS-a.
    record Category(long id, String name) {}
    record Created(long id) {}
    record Card(long id, String title, String summary, Category category, String author, Instant createdAt,
                Instant updatedAt, Instant publishedAt, boolean hasImage) {}
    record Article(long id, String title, String summary, String body, String bodyHtml, Category category, String author,
                   Instant createdAt, Instant updatedAt, Instant publishedAt, boolean hasImage, String imageAlt) {}
    record Page(List<Card> items, boolean hasMore) {}
    record ArticleInput(@NotNull @Positive Long categoryId, @NotBlank @Size(max = 160) String title,
                        @NotBlank @Size(max = 400) String summary, @NotBlank @Size(max = 20000) String body,
                        @Size(max = 20000) String bodyHtml) {}
}
