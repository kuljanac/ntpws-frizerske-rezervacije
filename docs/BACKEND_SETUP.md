# Backend – lokalno pokretanje i demonstracija

Tehnologija: Java 17, Spring Boot, Spring JDBC, PostgreSQL, Flyway, Spring Security.
Ne treba Docker.

Za pripremljeno Windows okruženje možeš koristiti `salon.cmd pokreni`,
`salon.cmd baza` i `salon.cmd testovi`. Ono koristi lokalni PostgreSQL na portu
55433, bazu `salon` za aplikaciju i `salon_test` za testove. Lozinke i podaci
čuvaju se u mapi lokalnog Windows korisnika. [Detaljne upute](DATABASE.md)

## Preduvjeti
- Java 17+
- Maven 3.9+
- PostgreSQL 15+ instaliran lokalno

Kao PostgreSQL administrator (zamijeni lozinku svojom, ne spremaj je u Git):

```sql
CREATE USER salon WITH PASSWORD 'LOKALNA_LOZINKA';
CREATE DATABASE salon OWNER salon;
```

Flyway prilikom pokretanja primjenjuje migracije V1–V13.
Za migraciju `btree_gist` korisnik mora imati odgovarajuća prava.

Postavi varijable okoline prije pokretanja:

| Varijabla | Značenje |
| --- | --- |
| `DB_URL` | `jdbc:postgresql://localhost:5432/salon` |
| `DB_USERNAME` | PostgreSQL korisnik `salon` |
| `DB_PASSWORD` | Lokalna lozinka iz baze |
| `SALON_ADMIN_EMAIL` | Admin e-mail za inicijalizaciju, opcionalno |
| `SALON_ADMIN_PASSWORD` | Admin lozinka, 12 znakova do 72 bajta, opcionalno |
| `SALON_EDITOR_EMAIL`, `SALON_EDITOR_PASSWORD` | Demo urednik, opcionalno |
| `SALON_USER_EMAIL`, `SALON_USER_PASSWORD` | Demo registrirani korisnik, opcionalno |

Postavi ih u okruženju procesa prije pokretanja. Na PowerShellu to su `$env:DB_URL`, `$env:DB_USERNAME`, `$env:DB_PASSWORD` i `$env:SALON_ADMIN_*`. `.env.example` prikazuje imena varijabli, a Spring Boot ih čita iz okruženja.

Admin račun se dodaje samo ako su obje `SALON_ADMIN_*` varijable postavljene;
postojeći račun se ne pregazi. Bez ovih varijabli aplikacija radi, ali nema
administratora za pozivanje `/api/admin/**`. Nemoj stavljati stvarne lozinke u Git.

Demo urednik i korisnik kreiraju se iz `SALON_EDITOR_*` i `SALON_USER_*` varijabli. Ulogu bilo kojeg računa administrator mijenja u **Administracija → Korisnici**; nova uloga vrijedi odmah, bez ponovne prijave. `EDITOR` može stvarati i uređivati svoje vijesti i slike te birati postojeću kategoriju. `ADMIN` može uređivati sve vijesti, objavljivati, povlačiti i brisati ih te upravljati kategorijama. Registracija dodjeljuje samo `CUSTOMER`.

```bash
cd backend
mvn test
mvn spring-boot:run
```

U testovima za `mvn test` koristi se **stvarna PostgreSQL baza**.
GitHub Actions na Ubuntu runneru podiže lokalni PostgreSQL; lokalno ti mora raditi
PostgreSQL i vrijediti `DB_*` varijable.

## Javni REST API

- `GET /api/services`
- `GET /api/employees`
- `GET /api/employees?serviceId=1`
- `GET /api/availability?employeeId=1&serviceId=1&date=2026-12-01`
- `POST /api/bookings`
- `POST /api/auth/register`
- `POST /api/auth/login`, `POST /api/auth/logout`, `GET /api/auth/me` — sesijska prijava (HTTP Basic za API klijente)

Primjer `POST /api/bookings`:

```json
{
  "employeeId": 1001,
  "serviceId": 1001,
  "customerName": "Ana Anic",
  "customerEmail": "ana@example.com",
  "startsAt": "2026-12-01T10:00:00+01:00"
}
```

Za demonstraciju kreiraj testne usluge, djelatnike i rasporede preko
`/api/admin/**` ili ručno pokreni `docs/demo_seed.sql` na praznoj razvojnoj bazi.
Ostali pozivi opisani su u `docs/API.md`.

## Sigurnost i ograničenja

- Korisnik se registrira isključivo kao CUSTOMER, lozinka je BCrypt hash.
- Admin endpointi zahtijevaju ADMIN ulogu.
- HTML/React radi na `http://localhost:5173` i taj se origin koristi za CORS u lokalnom razvoju.
- Preglednik koristi sesijski kolačić i CSRF token; HTTP Basic služi API klijentima. Na javnoj mreži obavezan je HTTPS i `SALON_COOKIE_SECURE=true`.
- Javni `POST /api/bookings` zasad nema zaštitu od botova ni rate limiting, zato ga nemoj javno izlagati.
- Termini se normaliziraju na `Europe/Zagreb` i pohranjuju u PostgreSQL TIMESTAMPTZ.
- Server računa završetak rezervacije iz trajanja usluge.
- Baza sprječava dvostruke aktivne rezervacije istog djelatnika.
- Admin može uređivati odsutnosti kroz `/api/admin/absences`; one blokiraju slobodne termine i rezervacije.
- Admin React sučelje može učitati puni katalog, dodjele usluga i tjedni raspored kroz `/api/admin/*` GET rute.
- Vrijeme rezervacije mora biti poravnato s intervalom prikaza (zadano 15 minuta).
- Termin iz `/api/availability` može postati zauzet; backend vraća 409.
- Admin može deaktivirati frizera/uslugu bez brisanja povijesti rezervacija.
- Ne unositi osobne podatke stvarnih klijenata u demo.
- Token za promjenu ili otkazivanje vraća se pri kreiranju rezervacije. U bazi se sprema SHA-256 sažetak i istek. Detalji su u [API ugovoru](API.md).
- Google Calendar je opcionalno uključen preko [varijabli i OAuth postavki](GOOGLE_CALENDAR.md).

## Prije javne objave

Dogovoriti e-mail potvrde, rate limiting i obradu osobnih podataka. Lokalni Vite proxy prosljeđuje API pozive. Za objavu gotovog React builda poslužitelj treba koristiti HTTPS, usmjeriti `/api/**` na backend i vratiti `index.html` za klijentske React rute.
