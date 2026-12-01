-- Primjer isključivo za razvojnu bazu. Pokrenuti nakon Flyway V7.
BEGIN;
INSERT INTO employees (id, display_name, active)
VALUES (1001, 'Ana Frizer', TRUE), (1002, 'Marko Barber', TRUE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO services (id, name, description, duration_minutes, price_eur, active)
VALUES (1001, 'Muško šišanje', 'Klasično šišanje i oblikovanje.', 30, 15.00, TRUE),
       (1002, 'Žensko šišanje', 'Pranje, šišanje i oblikovanje.', 60, 25.00, TRUE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO employee_services (employee_id, service_id)
VALUES (1001, 1001), (1001, 1002), (1002, 1001)
ON CONFLICT DO NOTHING;

INSERT INTO working_hours (employee_id, iso_day, start_time, end_time)
SELECT e.id, d.iso_day, TIME '09:00', TIME '17:00'
FROM (VALUES (1001), (1002)) e(id)
CROSS JOIN (VALUES (1), (2), (3), (4), (5)) d(iso_day)
ON CONFLICT (employee_id, iso_day) DO NOTHING;

INSERT INTO news_categories (name) VALUES ('Iz salona'), ('Njega kose') ON CONFLICT DO NOTHING;

INSERT INTO news_articles (category_id, title, summary, body, published_at)
SELECT id, 'Online rezervacije su otvorene', 'Odaberite frizera i rezervirajte svoj termin online.',
       'Nakon potvrde spremite privatnu poveznicu. Možete je upotrijebiti za promjenu ili otkazivanje termina.',
       now()
FROM news_categories
WHERE name = 'Iz salona' AND NOT EXISTS (
    SELECT 1 FROM news_articles WHERE title = 'Online rezervacije su otvorene'
);

INSERT INTO news_articles (category_id, title, summary, body, published_at)
SELECT id, 'Njega nakon šišanja', 'Savjeti za oblikovanje kod kuće.',
       'Nakon pranja nježno osušite kosu ručnikom i oblikujte je prema preporuci frizera.', now()
FROM news_categories
WHERE name = 'Njega kose' AND NOT EXISTS (
    SELECT 1 FROM news_articles WHERE title = 'Njega nakon šišanja'
);

INSERT INTO news_articles (category_id, title, summary, body)
SELECT id, 'Nova usluga u pripremi', 'Nacrt najave nove usluge.',
       'Uredništvo priprema detalje i datum objave.'
FROM news_categories
WHERE name = 'Iz salona' AND NOT EXISTS (
    SELECT 1 FROM news_articles WHERE title = 'Nova usluga u pripremi'
);

SELECT setval(pg_get_serial_sequence('employees', 'id'),
              GREATEST((SELECT max(id) FROM employees), (SELECT last_value FROM employees_id_seq)), true);
SELECT setval(pg_get_serial_sequence('services', 'id'),
              GREATEST((SELECT max(id) FROM services), (SELECT last_value FROM services_id_seq)), true);
COMMIT;
