# Model podataka

Migracije V1–V3 definiraju tablice `app_users`, `employees`, `services`, `employee_services`, `working_hours`, `employee_absences` i `appointments`. Korisnička uloga je polje tablice `app_users`.

`appointments` sprema podatke klijenta, djelatnika, uslugu, početak, završetak i status. PostgreSQL exclusion constraint zabranjuje preklapanje aktivnih termina istog djelatnika. V4 dodaje sažetak tokena i vrijeme isteka za samostalno upravljanje.

V5 dodaje `news_categories` i `news_articles`. Datum objave razlikuje nacrt od javne vijesti. V6 dodaje stabilni ključ kalendarskog događaja i `google_calendar_queue`. Okidač baze stavlja promjene rezervacija u red unutar iste transakcije.

Odnosi su prikazani u [ER dijagramu](ER_DIAGRAM.md).

V7 dodaje prikazno ime profila, autora vijesti, vrijeme izrade, sanitizirani
HTML i tablicu `news_images`. Starije vijesti zadržavaju običan tekst i
ostaju u nadležnosti administratora. Brisanje računa odvaja autorstvo od
vijesti, a brisanje vijesti uklanja pripadajuću sliku.

V8 i V9 dodaju tablicu `site_text` s tekstovima sučelja i porukama pogrešaka.
V10 dodaje `app_users.session_version` i `updated_at` (poništavanje otvorenih
sesija pri promjeni lozinke ili deaktivaciji) te rezultat sinkronizacije s
Google Calendarom: `appointments.calendar_synced_at`, `calendar_event_link`
i `google_calendar_queue.last_error`, `last_attempt_at`. V11 i V12 dodaju
tekstove za korisničke račune, administraciju korisnika i početnu stranicu,
a V13 poruke uz neispravna polja obrazaca.
Demo podaci (`docs/demo_seed.sql`) sadrže tri frizera, tri usluge, četiri
kategorije, šest objavljenih vijesti i dva nacrta.
