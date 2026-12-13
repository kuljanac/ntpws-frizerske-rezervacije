# ER model – rezervacije, korisnici i CMS

```mermaid
erDiagram
    EMPLOYEES ||--o{ EMPLOYEE_SERVICES : performs
    SERVICES ||--o{ EMPLOYEE_SERVICES : assigned
    EMPLOYEES ||--o{ WORKING_HOURS : has
    EMPLOYEES ||--o{ EMPLOYEE_ABSENCES : blocked_by
    EMPLOYEE_SERVICES ||--o{ APPOINTMENTS : booked
    APPOINTMENTS ||--o| GOOGLE_CALENDAR_QUEUE : queued
    NEWS_CATEGORIES ||--o{ NEWS_ARTICLES : groups
    APP_USERS |o--o{ NEWS_ARTICLES : authors
    NEWS_ARTICLES ||--o| NEWS_IMAGES : illustrates
    SITE_TEXT {
      varchar text_key PK
      text text_value
    }
    APP_USERS {
      bigint id PK
      varchar email UK
      varchar display_name
      varchar password_hash
      varchar role
      boolean active
      timestamptz created_at
      int session_version
      timestamptz updated_at
    }
    EMPLOYEES {
      bigint id PK
      varchar display_name
      boolean active
      timestamptz created_at
    }
    SERVICES {
      bigint id PK
      varchar name
      varchar description
      int duration_minutes
      numeric price_eur
      boolean active
    }
    EMPLOYEE_SERVICES {
      bigint employee_id PK,FK
      bigint service_id PK,FK
    }
    WORKING_HOURS {
      bigint employee_id PK,FK
      smallint iso_day PK
      time start_time
      time end_time
    }
    EMPLOYEE_ABSENCES {
      bigint id PK
      bigint employee_id FK
      timestamptz starts_at
      timestamptz ends_at
      varchar reason
    }
    GOOGLE_CALENDAR_QUEUE {
      bigint appointment_id PK,FK
      int attempts
      timestamptz next_attempt_at
      varchar last_error
      timestamptz last_attempt_at
    }
    NEWS_CATEGORIES {
      bigint id PK
      varchar name
    }
    NEWS_ARTICLES {
      bigint id PK
      bigint category_id FK
      bigint author_id FK
      varchar title
      varchar summary
      text body
      text body_html
      timestamptz created_at
      timestamptz updated_at
      timestamptz published_at
    }
    NEWS_IMAGES {
      bigint article_id PK,FK
      text media_type
      bytea image_data
      varchar alt_text
    }
    APPOINTMENTS {
      bigint id PK
      bigint employee_id FK
      bigint service_id FK
      varchar customer_name
      varchar customer_email
      varchar status
      timestamptz starts_at
      timestamptz ends_at
      bytea manage_token_hash UK
      timestamptz manage_token_expires_at
      uuid calendar_event_key
      timestamptz calendar_synced_at
      varchar calendar_event_link
    }
```

## Napomene uz model

- `employee_services` je vezna tablica M:N između frizera i usluge.
- `appointments` sadrži složeni strani ključ `(employee_id, service_id)` na `employee_services`.
- `working_hours` u prvoj verziji ima **jedan interval po danu** za pojedinog djelatnika.
- `app_users` služi prijavi i dodjeli uloga. Gost upravlja rezervacijom privatnim tokenom, čiji se sažetak i istek spremaju uz termin.
- Zabrana vremenskog preklapanja za aktivne rezervacije istog djelatnika izvedena je PostgreSQL exclusion ograničenjem.
- `published_at` je `NULL` dok je vijest nacrt. Svaka vijest pripada jednoj kategoriji.
- `google_calendar_queue` ima najviše jedan zapis po rezervaciji. Nakon sinkronizacije zapis se uklanja, a stabilni ključ događaja ostaje na rezervaciji.
- `app_users.email` ima jedinstveni indeks nad `lower(email)`, pa ista adresa ne može postojati dvaput ni s drukčijim velikim i malim slovima.
- `app_users.session_version` raste pri promjeni lozinke i deaktivaciji. Sesija s manjom vrijednošću odbija se pri sljedećem zahtjevu.
- `appointments.calendar_synced_at` i `calendar_event_link` čuvaju rezultat zadnjeg uspješnog odgovora Google Calendara.
- `site_text` sadrži tekstove sučelja i poruke pogrešaka koje backend vraća u JSON-u.

## Pravila brisanja povezanih zapisa

| Veza | Pravilo | Posljedica |
| --- | --- | --- |
| `news_articles.category_id` → `news_categories` | bez kaskade (RESTRICT) | Kategorija s vijestima ne može se obrisati; API vraća 409 |
| `news_articles.author_id` → `app_users` | `ON DELETE SET NULL` | Vijest ostaje, autor se prikazuje kao „Uredništvo” |
| `news_images.article_id` → `news_articles` | `ON DELETE CASCADE` | Brisanje vijesti briše i njenu sliku |
| `employee_services`, `working_hours`, `employee_absences` → `employees` | `ON DELETE CASCADE` | Djelatnici se u aplikaciji samo deaktiviraju, pa povijest ostaje |
| `appointments (employee_id, service_id)` → `employee_services` | RESTRICT | Dodjela koja se koristi u rezervacijama ne može se ukloniti (409) |
| `google_calendar_queue.appointment_id` → `appointments` | `ON DELETE CASCADE` | Red se čisti zajedno s rezervacijom |

Transakcije: rezervacija i promjena termina zaključavaju redak djelatnika. Upis slike i oznaka izmjene vijesti spremaju se zajedno. Okidač za red kalendara izvodi se u istoj transakciji kao i promjena rezervacije.
