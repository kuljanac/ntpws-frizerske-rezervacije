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
    APP_USERS {
      bigint id PK
      varchar email UK
      varchar display_name
      varchar password_hash
      varchar role
      boolean active
      timestamptz created_at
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
