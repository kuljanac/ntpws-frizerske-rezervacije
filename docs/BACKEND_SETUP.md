# Backend - upute za pokretanje (Marino)

Ovo je samostalni Java 17 / Spring Boot / PostgreSQL backend za projekt iz kolegija.
Ne koristi Docker.

## Preduvjeti

- Java JDK 17 ili noviji
- Maven 3.9+
- PostgreSQL 15+ (lokalno)
- Kreirana baza i korisnik s ovlastima za tablice i CREATE EXTENSION btree_gist

Primjer SQL-a u psql-u, kao administratorski korisnik:

```sql
CREATE USER salon WITH PASSWORD 'promijeni-ovu-lozinku';
CREATE DATABASE salon OWNER salon;
```

Za lokalni razvoj postavi varijable okoline `DB_URL`,
`DB_USERNAME` i `DB_PASSWORD`. Nemoj spremati lozinke u Git.

```bash
cd backend
mvn test
mvn spring-boot:run
```

Flyway pri startu primjenjuje postojeći `V1__init.sql`.
Povezivanje s bazom i migracija moraju uspjeti prije korištenja API-ja.

## Dostupne rute

| Metoda | Ruta | Namjena |
| --- | --- | --- |
| GET | /api/services | Aktivne usluge |
| GET | /api/employees | Aktivni djelatnici |
| GET | /api/employees?serviceId=1 | Djelatnici koji rade uslugu |
| GET | /api/availability?employeeId=1&serviceId=1&date=2026-12-01 | Slobodni slotovi |
| POST | /api/bookings | Kreiranje rezervacije |

Primjer POST zahtjeva:

```json
{
  "employeeId": 1,
  "serviceId": 1,
  "customerName": "Ana Anic",
  "customerEmail": "ana@example.com",
  "customerPhone": "+385991234567",
  "startsAt": "2026-12-01T10:00:00+01:00"
}
```

Povrat: HTTP 201 i podaci o rezervaciji (bez osobnih podataka).
Pogreška ulaza: HTTP 400; nedostupna usluga/djelatnik: HTTP 404;
zauzet termin: HTTP 409.

## Sigurnost i ograničenja

- Vrijeme rezervacije server računa iz trajanja usluge, ne prima proizvoljan kraj od klijenta.
- Server provjerava je li zaposlenik aktivan, radi li odabranu uslugu, je li vrijeme u budućnosti i nalazi li se unutar radnog vremena.
- Rezervacije se serijaliziraju zaključavanjem retka zaposlenika (`FOR UPDATE`), uz PostgreSQL exclusion constraint protiv preklapanja.
- Termini se računaju u vremenskoj zoni Europe/Zagreb, a spremaju kao instanti u `TIMESTAMPTZ`.
- Prikaz slobodnih termina nije garancija: drugi korisnik može rezervirati isti slot prije potvrde; pri rezervaciji se zato ponovno validira.
- Ovo je samo prvi javni MVP. Autentifikacija, rate limiting, admin CRUD, odsutnosti, testiranje na pravom PostgreSQL-u i Google Calendar još nisu implementirani.
- Trenutačni endpoint za unos rezervacije je javan, što je prikladno samo za lokalni razvoj; za javnu objavu treba uvesti zaštitu od automatiziranih prijava i pravila obrade osobnih podataka.
- Ne koristiti stvarne podatke korisnika u demonstraciji.

## Demonstracija bez stvarnih korisničkih podataka

U `docs/demo_seed.sql` nalazi se primjer testnih usluga/djelatnika/radnog vremena.
Pokreni skriptu ručno nakon uspješne Flyway migracije; nije automatski seed.
