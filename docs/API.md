# REST API – ugovor za React i backend (studeni 2026.)

API base URL: `http://localhost:8080`. Vremenska zona salona: `Europe/Zagreb`.

## Javni endpointi (implementirani)

| Metoda | Ruta | Rezultat |
| --- | --- | --- |
| GET | `/api/services` | Aktivne usluge (`id, name, description, durationMinutes, priceEur`) |
| GET | `/api/employees` | Aktivni frizeri (`id, displayName`) |
| GET | `/api/employees?serviceId=1` | Aktivni frizeri koji obavljaju uslugu |
| GET | `/api/availability?employeeId=1&serviceId=1&date=2026-12-01` | Polje intervala `startsAt, endsAt`, svako s vremenskim pomakom |
| POST | `/api/bookings` | Uspješna rezervacija: 201; zauzet termin: 409 |
| POST | `/api/auth/register` | Registracija CUSTOMER računa, 201 |

Primjer rezervacije:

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

`startsAt` je ISO-8601 datum/vrijeme s offsetom. Backend računa završetak prema trajanju usluge i provjerava stvarno radno vrijeme.

## Autentifikacija (implementirano)

`POST /api/auth/register`:

```json
{"email":"ana@example.com","password":"najmanje12znakova"}
```

Povrat sadrži `id`, `email` i `role: CUSTOMER`.
`GET /api/auth/me` vraća podatke prijavljenog korisnika; koristi se HTTP Basic.
Primjer za lokalno testiranje: `curl -u 'ana@example.com:najmanje12znakova' http://localhost:8080/api/auth/me`.

Lozinke se u bazi čuvaju kao BCrypt hash, a korisnik se registracijom ne može promovirati u ulogu ADMIN.
HTTP Basic namijenjen je demonstraciji i smije se koristiti preko interneta samo uz HTTPS.

## Administratorski endpointi (implementirani; zahtijevaju ulogu ADMIN)

| Metoda | Ruta | Tijelo / djelovanje |
| --- | --- | --- |
| POST | `/api/admin/services` | `{"name":"Šišanje","description":"...","durationMinutes":30,"priceEur":15.00}` |
| PUT | `/api/admin/services/{id}` | Isto tijelo, zamjena podataka |
| DELETE | `/api/admin/services/{id}` | Deaktivira uslugu; ne briše rezervacije |
| POST | `/api/admin/employees` | `{"displayName":"Ana Frizer"}` |
| PUT | `/api/admin/employees/{id}` | Ime djelatnika |
| DELETE | `/api/admin/employees/{id}` | Deaktivira djelatnika |
| POST | `/api/admin/employees/{employeeId}/services/{serviceId}` | Dodaje vezu frizer-usluga |
| DELETE | `/api/admin/employees/{employeeId}/services/{serviceId}` | Uklanja vezu ako nema povezanih rezervacija |
| PUT | `/api/admin/employees/{employeeId}/hours/{day}` | `{"startTime":"09:00","endTime":"17:00"}` |
| DELETE | `/api/admin/employees/{employeeId}/hours/{day}` | Briše radno vrijeme za dan |
| GET | `/api/admin/bookings` | Posljednjih 100 rezervacija; sadrži osobne podatke |
| PUT | `/api/admin/bookings/{id}/cancel` | Otkazuje PENDING ili CONFIRMED |

`day`: ISO 1=ponedjeljak ... 7=nedjelja.

## Administratorski prikazi za React (implementirano)

GET rute zahtijevaju HTTP Basic prijavu s ulogom ADMIN i prikazuju i deaktivirane zapise:

| Ruta | Polja |
| --- | --- |
| `GET /api/admin/services` | `id, name, description, durationMinutes, priceEur, active` |
| `GET /api/admin/employees` | `id, displayName, active` |
| `GET /api/admin/employee-services` | `employeeId, serviceId` |
| `GET /api/admin/working-hours` | `employeeId, isoDay, startTime, endTime` |

## Odsutnosti frizera / godišnji odmori (implementirano)

- `GET /api/admin/absences` – do 1000 zapisa, opcionalno `?employeeId=1`.
- `POST /api/admin/absences` – dodaje blokirani interval, status 201.
- `DELETE /api/admin/absences/{id}` – briše blokadu.

Primjer:

```json
{
  "employeeId": 1,
  "startsAt": "2026-12-01T09:00:00+01:00",
  "endsAt": "2026-12-03T17:00:00+01:00",
  "reason": "Godišnji odmor"
}
```

Datumi su ISO-8601 s offsetom; interval je poluotvoren. Odsutnost može trajati
najviše 366 dana. Ako u razdoblju već postoje aktivne rezervacije, administrator
prvo mora otkazati te rezervacije (409). Izostanak uklanja pripadajuće slotove
iz javne dostupnosti i onemogućuje novi booking (409). Promjene odsutnosti
i kreiranje rezervacije serijalizirani su zaključavanjem retka djelatnika.

Kreiranje rezervacije sada zahtijeva i poravnanje početka termina
s konfiguriranim intervalom slotova (zadano svakih 15 minuta od otvaranja).

## Statusni kodovi

- 200: uspješan GET/PUT/DELETE (određene PUT/DELETE rute vraćaju prazno tijelo)
- 201: kreirana rezervacija/usluga/djelatnik/korisnik
- 400: nevaljan ulaz ili vrijeme izvan rasporeda
- 401: prijava nedostaje ili je pogrešna
- 403: korisnik nema ADMIN ulogu
- 404: nepostojeća usluga, djelatnik ili zapis
- 409: zauzet termin ili druga poslovna kolizija

## Planirano / nije implementirano

- `GET /api/bookings/me` i samostalno otkazivanje rezervacije (potrebno definirati povezivanje rezervacije s korisnikom ili sigurni token)
- Stranični prikaz administrativnih rezervacija (trenutačno limit 100)
- REST API za CMS: vijesti, kategorije, nacrti i pretraživanje (Tomislav)
- Sinkronizacija s Google Calendar API-jem (Tomislav)
- Pregled i validacija već pripremljenih dokumenata: `docs/openapi.yaml`, `docs/schemas/booking-request.schema.json` i `docs/ER_DIAGRAM.md`
- Produkcijska prijava, rate limiting, e-mail potvrda i obrada osobnih podataka

**Napomena za frontend:** lista slobodnih termina može zastarjeti. Nakon HTTP 409 ponovno učitati `/api/availability`.
