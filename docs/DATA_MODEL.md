# Model podataka

Migracije V1–V3 definiraju tablice `app_users`, `employees`, `services`, `employee_services`, `working_hours`, `employee_absences` i `appointments`. Korisnička uloga je polje tablice `app_users`.

`appointments` sprema podatke klijenta, djelatnika, uslugu, početak, završetak i status. PostgreSQL exclusion constraint zabranjuje preklapanje aktivnih termina istog djelatnika. V4 dodaje sažetak tokena i vrijeme isteka za samostalno upravljanje.

V5 dodaje `news_categories` i `news_articles`. Datum objave razlikuje nacrt od javne vijesti. V6 dodaje stabilni ključ kalendarskog događaja i `google_calendar_queue`. Okidač baze stavlja promjene rezervacija u red unutar iste transakcije.

Odnosi su prikazani u [ER dijagramu](ER_DIAGRAM.md).
