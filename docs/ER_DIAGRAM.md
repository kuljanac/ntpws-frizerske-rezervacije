# ER model – rezervacije i korisnici

```mermaid
erDiagram
    EMPLOYEES ||--o{ EMPLOYEE_SERVICES : performs
    SERVICES ||--o{ EMPLOYEE_SERVICES : assigned
    EMPLOYEES ||--o{ WORKING_HOURS : has
    EMPLOYEES ||--o{ EMPLOYEE_ABSENCES : blocked_by
    EMPLOYEE_SERVICES ||--o{ APPOINTMENTS : booked
    APP_USERS {
      bigint id PK
      varchar email UK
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
    APPOINTMENTS {
      bigint id PK
      bigint employee_id FK
      bigint service_id FK
      varchar customer_name
      varchar customer_email
      varchar status
      timestamptz starts_at
      timestamptz ends_at
    }
```

## Napomene uz model

- `employee_services` je vezna tablica M:N između frizera i usluge.
- `appointments` sadrži složeni strani ključ `(employee_id, service_id)` na `employee_services`.
- `working_hours` u prvoj verziji ima **jedan interval po danu** za pojedinog djelatnika.
- `app_users` zasad služi prijavi i dodjeli uloga. Javni booking gostiju **nije vezan** na korisnički račun, jer se vlasništvo rezervacije još treba projektirati.
- Zabrana vremenskog preklapanja za aktivne rezervacije istog djelatnika izvedena je PostgreSQL exclusion ograničenjem.
- CMS/vijesti i povezivanje s Google Calendar namjerno nisu u ovom modelu; zasebni su dio projekta.
