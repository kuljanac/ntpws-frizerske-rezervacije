ALTER TABLE app_users ADD COLUMN display_name VARCHAR(80);

ALTER TABLE news_articles
    ADD COLUMN author_id BIGINT REFERENCES app_users(id) ON DELETE SET NULL,
    ADD COLUMN created_at TIMESTAMPTZ,
    ADD COLUMN body_html TEXT;

UPDATE news_articles SET created_at = updated_at;
ALTER TABLE news_articles ALTER COLUMN created_at SET DEFAULT now(),
    ALTER COLUMN created_at SET NOT NULL;
CREATE INDEX news_articles_author_idx ON news_articles (author_id);

CREATE TABLE news_images (
    article_id BIGINT PRIMARY KEY REFERENCES news_articles(id) ON DELETE CASCADE,
    media_type TEXT NOT NULL CHECK (media_type IN ('image/png', 'image/jpeg')),
    image_data BYTEA NOT NULL CHECK (octet_length(image_data) BETWEEN 1 AND 2097152),
    alt_text VARCHAR(160) NOT NULL CHECK (btrim(alt_text) <> '')
);
