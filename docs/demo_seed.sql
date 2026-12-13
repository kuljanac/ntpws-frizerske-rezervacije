-- Demo podaci isključivo za razvojnu bazu. Pokrenuti nakon Flyway migracija (V11)
-- i nakon prvog pokretanja backenda, koji iz lokalnih postavki kreira račune
-- admin@salon.local, urednik@salon.local i korisnik@salon.local.
-- Skripta je idempotentna: ponovno pokretanje ne duplicira zapise.
-- Imena su izmišljena; ne koristiti stvarne osobne podatke.
BEGIN;
INSERT INTO employees (id, display_name, active)
VALUES (1001, 'Ana Frizer', TRUE), (1002, 'Marko Barber', TRUE), (1003, 'Lea Stilistica', TRUE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO services (id, name, description, duration_minutes, price_eur, active)
VALUES (1001, 'Muško šišanje', 'Klasično šišanje i oblikovanje.', 30, 15.00, TRUE),
       (1002, 'Žensko šišanje', 'Pranje, šišanje i oblikovanje.', 60, 25.00, TRUE),
       (1003, 'Bojanje kose', 'Savjetovanje, bojanje i njega nakon bojanja.', 90, 45.00, TRUE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO employee_services (employee_id, service_id)
VALUES (1001, 1001), (1001, 1002), (1002, 1001), (1003, 1002), (1003, 1003)
ON CONFLICT DO NOTHING;

INSERT INTO working_hours (employee_id, iso_day, start_time, end_time)
SELECT e.id, d.iso_day, TIME '09:00', TIME '17:00'
FROM (VALUES (1001), (1002)) e(id)
CROSS JOIN (VALUES (1), (2), (3), (4), (5)) d(iso_day)
ON CONFLICT (employee_id, iso_day) DO NOTHING;

-- Lea radi od utorka do subote, pa je u ponedjeljak bez slobodnih termina.
INSERT INTO working_hours (employee_id, iso_day, start_time, end_time)
SELECT 1003, d.iso_day, TIME '10:00', TIME '18:00'
FROM (VALUES (2), (3), (4), (5), (6)) d(iso_day)
ON CONFLICT (employee_id, iso_day) DO NOTHING;

INSERT INTO news_categories (name)
VALUES ('Iz salona'), ('Njega kose'), ('Trendovi'), ('Akcije i pogodnosti')
ON CONFLICT DO NOTHING;

-- Vijesti: šest objavljenih u četiri kategorije i dva nacrta (jedan urednikov, jedan bez autora).
INSERT INTO news_articles (category_id, title, summary, body, body_html, author_id, created_at, updated_at, published_at)
SELECT c.id, v.title, v.summary, v.body, v.body_html,
       (SELECT id FROM app_users WHERE lower(email) = v.author),
       now() - v.age, now() - v.age,
       CASE WHEN v.published THEN now() - v.age END
FROM (VALUES
    ('Iz salona', 'Online rezervacije su otvorene', 'Odaberite frizera i rezervirajte svoj termin online.',
     'Nakon potvrde spremite privatnu poveznicu. Možete je upotrijebiti za promjenu ili otkazivanje termina.',
     '<p>Nakon potvrde spremite <strong>privatnu poveznicu</strong>. Možete je upotrijebiti za promjenu ili otkazivanje termina.</p>',
     'urednik@salon.local', interval '20 days', TRUE),
    ('Njega kose', 'Njega nakon šišanja', 'Savjeti za oblikovanje kod kuće.',
     'Nakon pranja nježno osušite kosu ručnikom i oblikujte je prema preporuci frizera.',
     '<p>Nakon pranja nježno osušite kosu ručnikom i oblikujte je prema preporuci frizera.</p>',
     'urednik@salon.local', interval '14 days', TRUE),
    ('Trendovi', 'Kratke frizure ove zime', 'Lagani slojevi i prirodne boje obilježavaju sezonu.',
     'Ove zime prevladavaju kratke frizure s laganim slojevima. Popularne su prirodne nijanse i mekani prijelazi.',
     '<p>Ove zime prevladavaju kratke frizure s <em>laganim slojevima</em>.</p><ul><li>prirodne nijanse</li><li>mekani prijelazi</li><li>jednostavno održavanje</li></ul>',
     'urednik@salon.local', interval '9 days', TRUE),
    ('Akcije i pogodnosti', 'Popust za prvi posjet', 'Novi klijenti ostvaruju 10 % popusta na prvo šišanje.',
     'Pri prvoj online rezervaciji ostvarujete 10 % popusta na šišanje. Popust se obračunava u salonu.',
     '<p>Pri prvoj online rezervaciji ostvarujete <strong>10 % popusta</strong> na šišanje.</p><p>Popust se obračunava u salonu.</p>',
     'urednik@salon.local', interval '5 days', TRUE),
    ('Njega kose', 'Kako odabrati pravi šampon', 'Vrsta kose određuje koji je šampon najbolji izbor.',
     'Za masnu kosu birajte blage šampone za svakodnevnu uporabu, a za suhu kosu proizvode s dodatnom hidratacijom.',
     '<h2>Masna kosa</h2><p>Birajte blage šampone za svakodnevnu uporabu.</p><h2>Suha kosa</h2><p>Birajte proizvode s dodatnom hidratacijom.</p>',
     'admin@salon.local', interval '2 days', TRUE),
    ('Iz salona', 'Blagdansko radno vrijeme', 'Provjerite slobodne termine prije blagdana.',
     'U blagdanskom razdoblju radno vrijeme frizera može se razlikovati. Slobodni termini u rezervacijama uvijek su ažurni.',
     '<p>U blagdanskom razdoblju radno vrijeme frizera može se razlikovati.</p><p>Slobodni termini u rezervacijama uvijek su ažurni.</p>',
     'admin@salon.local', interval '1 day', TRUE),
    ('Iz salona', 'Nova usluga u pripremi', 'Nacrt najave nove usluge.',
     'Uredništvo priprema detalje i datum objave.', NULL,
     'nepostojeci@salon.local', interval '3 days', FALSE),
    ('Akcije i pogodnosti', 'Zimska akcija bojanja', 'Nacrt: pogodnost za bojanje kose u siječnju.',
     'Urednik priprema uvjete akcije. Vijest ostaje nacrt dok je administrator ne objavi.',
     '<p>Urednik priprema uvjete akcije. Vijest ostaje <em>nacrt</em> dok je administrator ne objavi.</p>',
     'urednik@salon.local', interval '12 hours', FALSE)
) AS v(category, title, summary, body, body_html, author, age, published)
JOIN news_categories c ON c.name = v.category
WHERE NOT EXISTS (SELECT 1 FROM news_articles a WHERE a.title = v.title);

SELECT setval(pg_get_serial_sequence('employees', 'id'),
              GREATEST((SELECT max(id) FROM employees), (SELECT last_value FROM employees_id_seq)), true);
SELECT setval(pg_get_serial_sequence('services', 'id'),
              GREATEST((SELECT max(id) FROM services), (SELECT last_value FROM services_id_seq)), true);
COMMIT;
