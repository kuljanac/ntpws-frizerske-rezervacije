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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

@Service
class NewsService {
    private static final int PAGE_SIZE = 20;
    private static final String FROM_ARTICLES = """
        FROM news_articles a JOIN news_categories c ON c.id = a.category_id
        """;
    private static final String CARD_COLUMNS = """
        a.id, a.title, a.summary, a.updated_at, a.published_at, c.id AS category_id, c.name AS category_name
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

    Page articles(String query, Long categoryId, int page, Boolean published) {
        String sql = "SELECT " + CARD_COLUMNS + FROM_ARTICLES + """
            WHERE (CAST(:category AS bigint) IS NULL OR a.category_id = :category)
              AND (CAST(:published AS boolean) IS NULL OR (a.published_at IS NOT NULL) = :published)
              AND (strpos(lower(a.title), lower(:query)) > 0 OR strpos(lower(a.summary), lower(:query)) > 0
                   OR strpos(lower(a.body), lower(:query)) > 0)
            """;
        sql += Boolean.TRUE.equals(published)
            ? " ORDER BY a.published_at DESC, a.id DESC"
            : " ORDER BY a.updated_at DESC, a.id DESC";
        sql += " LIMIT :limit OFFSET :offset";
        var args = new MapSqlParameterSource("query", query.strip())
            .addValue("category", categoryId).addValue("published", published)
            .addValue("limit", PAGE_SIZE + 1).addValue("offset", (long) page * PAGE_SIZE);
        List<Card> articles = jdbc.query(sql, args, (rs, row) -> card(rs));
        return new Page(articles.subList(0, Math.min(PAGE_SIZE, articles.size())), articles.size() > PAGE_SIZE);
    }

    Article article(long id, boolean publicOnly) {
        String sql = "SELECT " + CARD_COLUMNS + ", a.body " + FROM_ARTICLES + " WHERE a.id = :id";
        if (publicOnly) {
            sql += " AND a.published_at IS NOT NULL";
        }
        RowMapper<Article> mapper = (rs, row) -> {
            Card card = card(rs);
            return new Article(card.id(), card.title(), card.summary(), rs.getString("body"), card.category(),
                card.updatedAt(), card.publishedAt());
        };
        return jdbc.query(sql, id(id), mapper).stream().findFirst()
            .orElseThrow(() -> new BookingException(HttpStatus.NOT_FOUND, "Vijest nije pronađena"));
    }

    Created createCategory(String name) {
        try {
            return new Created(jdbc.queryForObject("INSERT INTO news_categories (name) VALUES (:name) RETURNING id",
                new MapSqlParameterSource("name", name.strip()), Long.class));
        } catch (DuplicateKeyException ex) {
            throw new BookingException(HttpStatus.CONFLICT, "Kategorija s tim nazivom već postoji");
        }
    }

    void updateCategory(long id, String name) {
        try {
            requireUpdated(jdbc.update("UPDATE news_categories SET name = :name WHERE id = :id",
                id(id).addValue("name", name.strip())), "Kategorija nije pronađena");
        } catch (DuplicateKeyException ex) {
            throw new BookingException(HttpStatus.CONFLICT, "Kategorija s tim nazivom već postoji");
        }
    }

    void deleteCategory(long id) {
        try {
            requireUpdated(jdbc.update("DELETE FROM news_categories WHERE id = :id", id(id)),
                "Kategorija nije pronađena");
        } catch (DataIntegrityViolationException ex) {
            throw new BookingException(HttpStatus.CONFLICT, "Kategorija se koristi u vijestima");
        }
    }

    Created createArticle(ArticleInput input) {
        try {
            return new Created(jdbc.queryForObject("""
                INSERT INTO news_articles (category_id, title, summary, body)
                VALUES (:category, :title, :summary, :body) RETURNING id
                """, fields(input), Long.class));
        } catch (DataIntegrityViolationException ex) {
            throw new BookingException(HttpStatus.NOT_FOUND, "Kategorija nije pronađena");
        }
    }

    void updateArticle(long id, ArticleInput input) {
        try {
            requireUpdated(jdbc.update("""
                UPDATE news_articles SET category_id = :category, title = :title, summary = :summary,
                    body = :body, updated_at = now()
                WHERE id = :id
                """, fields(input).addValue("id", id)), "Vijest nije pronađena");
        } catch (DataIntegrityViolationException ex) {
            throw new BookingException(HttpStatus.NOT_FOUND, "Kategorija nije pronađena");
        }
    }

    void setPublication(long id, boolean published) {
        requireUpdated(jdbc.update("""
            UPDATE news_articles
            SET published_at = CASE WHEN :published THEN COALESCE(published_at, now()) ELSE NULL END,
                updated_at = CASE WHEN :published <> (published_at IS NOT NULL) THEN now() ELSE updated_at END
            WHERE id = :id
            """, id(id).addValue("published", published)), "Vijest nije pronađena");
    }

    void deleteArticle(long id) {
        requireUpdated(jdbc.update("DELETE FROM news_articles WHERE id = :id", id(id)), "Vijest nije pronađena");
    }

    private static MapSqlParameterSource id(long id) {
        return new MapSqlParameterSource("id", id);
    }

    private static MapSqlParameterSource fields(ArticleInput input) {
        return new MapSqlParameterSource("category", input.categoryId())
            .addValue("title", input.title().strip()).addValue("summary", input.summary().strip())
            .addValue("body", input.body().strip());
    }

    private static Card card(ResultSet rs) throws SQLException {
        var published = rs.getObject("published_at", OffsetDateTime.class);
        return new Card(rs.getLong("id"), rs.getString("title"), rs.getString("summary"),
            new Category(rs.getLong("category_id"), rs.getString("category_name")),
            rs.getObject("updated_at", OffsetDateTime.class).toInstant(),
            published == null ? null : published.toInstant());
    }

    private static void requireUpdated(int rows, String message) {
        if (rows == 0) {
            throw new BookingException(HttpStatus.NOT_FOUND, message);
        }
    }

    record Category(long id, String name) {}
    record Created(long id) {}
    record Card(long id, String title, String summary, Category category, Instant updatedAt, Instant publishedAt) {}
    record Article(long id, String title, String summary, String body, Category category, Instant updatedAt,
                   Instant publishedAt) {}
    record Page(List<Card> items, boolean hasMore) {}
    record ArticleInput(@NotNull @Positive Long categoryId, @NotBlank @Size(max = 160) String title,
                        @NotBlank @Size(max = 400) String summary, @NotBlank @Size(max = 20000) String body) {}
}
