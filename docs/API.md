# REST API

Strojno čitljiv ugovor: [openapi.yaml](openapi.yaml) (OpenAPI 3.0.3, provjera `npm run check:api`).
Format razmjene je **JSON** (`Content-Type: application/json; charset=UTF-8`), osim slika vijesti.

- Lokalna adresa: `http://localhost:5173/api` (Vite prosljeđuje na backend `http://127.0.0.1:8080/api`)
- Vremena su ISO-8601 s pomakom, npr. `2026-12-15T10:00:00+01:00`. Vremenska zona salona je `Europe/Zagreb`.
- React aplikacija koristi isti API za sve podatke: popis i detalj vijesti, rezervacije, CMS, administraciju i profil.

## Autentifikacija

| Način | Tko ga koristi | Kako |
| --- | --- | --- |
| Sesijski kolačić | React u pregledniku | `POST /api/auth/login` postavlja HttpOnly kolačić `JSESSIONID`. Uz svaki `POST`, `PUT` i `DELETE` šalje se zaglavlje `X-XSRF-TOKEN` s vrijednošću kolačića `XSRF-TOKEN`. |
| HTTP Basic | curl, Postman, skripte | `Authorization: Basic base64(email:lozinka)`. CSRF token nije potreban jer strana stranica ne može dodati to zaglavlje. |

Javne rezervacije (`/api/bookings/**`) i registracija ne koriste kolačić pa ne traže CSRF token.
Neovlašten zahtjev nikad ne prikazuje dijaloški okvir preglednika. Poslužitelj ne šalje `WWW-Authenticate`.

## Oblik pogreške i statusni kodovi

Svaka pogreška ima isti oblik. Poruka dolazi iz tablice `site_text` i ne sadrži SQL, putanje ni stack trace.

```json
{ "status": 404, "message": "Vijest nije pronađena", "timestamp": "2026-12-13T12:00:00Z" }
```

| Kod | Značenje u ovom API-ju |
| --- | --- |
| 200 | Uspješan dohvat ili izmjena s tijelom odgovora |
| 201 | Zapis je stvoren (rezervacija, korisnik, vijest, kategorija, usluga, frizer, odsutnost) |
| 204 | Uspjeh bez tijela (izmjena vijesti, objava, brisanje, odjava, promjena lozinke) |
| 400 | Nedostaje polje, pogrešan tip ili nedopuštena vrijednost |
| 401 | Prijava nedostaje ili je istekla, ili su e-mail i lozinka pogrešni |
| 403 | Uloga nema ovlast, CSRF token nije valjan, deaktiviran račun ili izmjena vlastitog računa u administraciji |
| 404 | Zapis ne postoji ili ga korisnik ne smije vidjeti (nacrt, tuđa vijest) |
| 405 / 415 | Metoda nije podržana / neispravan format tijela ili slike |
| 409 | Poslovni konflikt: zauzet termin, postojeći e-mail ili kategorija, kategorija s vijestima |
| 410 | Poveznica za upravljanje rezervacijom je istekla |
| 413 | Slika je veća od 2 MB |
| 500 | Neočekivana pogreška; detalji su samo u logu poslužitelja |

## Uloge

| Oznaka | Uloga | Pristup API-ju |
| --- | --- | --- |
| — | Posjetitelj | Javne rute: usluge, frizeri, termini, rezervacija, vijesti, registracija, prijava |
| `CUSTOMER` | Registrirani korisnik | Uz javno: `/api/auth/me`, `/api/auth/password`, odjava |
| `EMPLOYEE` | Djelatnik | Isto kao `CUSTOMER` (uloga postoji u modelu za buduće proširenje) |
| `EDITOR` | Urednik | Uz to: `/api/cms/**` za **vlastite** vijesti i slike, popis kategorija |
| `ADMIN` | Administrator | Sve: sve vijesti, objava i brisanje, kategorije, `/api/admin/**`, korisnici i uloge |

---

## 1. Prijava i korisnički račun

### POST /api/auth/register
Ovlasti: javno. Tijelo: `email` (valjan, do 254 znaka), `password` (12 znakova do 72 bajta). Uloga je uvijek `CUSTOMER`; poslano polje `role` se zanemaruje.

```bash
curl -X POST http://localhost:5173/api/auth/register -H "Content-Type: application/json" \
  -d '{"email":"ana@example.test","password":"lozinka-od-12-znakova"}'
```
```json
201 { "id": 7, "email": "ana@example.test", "role": "CUSTOMER" }
```
Pogreške: 400 nevaljan e-mail ili lozinka, 409 e-mail je već registriran (bez obzira na velika i mala slova).

### GET /api/auth/csrf
Ovlasti: javno. Postavlja kolačić `XSRF-TOKEN` i vraća **204**. React ga poziva samo ako kolačić još ne postoji.

### POST /api/auth/login
Ovlasti: javno, uz `X-XSRF-TOKEN`. Tijelo: `email`, `password`. Uspjeh obnavlja identifikator sesije i CSRF token.

```json
POST { "email": "urednik@salon.local", "password": "…" }
200  { "id": 2, "email": "urednik@salon.local", "role": "EDITOR", "displayName": "Iva Urednica" }
```
Pogreške: 400 prazno polje, 401 „Pogrešan e-mail ili lozinka.”, 403 „Račun je deaktiviran.” ili nedostaje CSRF token.

### POST /api/auth/logout
Ovlasti: sesija + `X-XSRF-TOKEN`. Poništava sesiju i briše `JSESSIONID`. Odgovor **204**. Pogreška: 403 bez CSRF tokena.

### GET /api/auth/me
Ovlasti: prijavljeni korisnik. Odgovor 200 `{id, email, role, displayName}`. Pogreška: 401 „Prijavite se za nastavak.”

### PUT /api/auth/me
Ovlasti: prijavljeni korisnik. Mijenja **samo** prikazno ime; polja `role` ili `email` u tijelu se zanemaruju.

```json
PUT { "displayName": "Ana Urednica" }
200 { "id": 2, "email": "urednik@salon.local", "role": "EDITOR", "displayName": "Ana Urednica" }
```
Pogreške: 400 prazno ili predugo ime (više od 80 znakova), 401, 403 bez CSRF tokena.

### PUT /api/auth/password
Ovlasti: prijavljeni korisnik. Tijelo: `currentPassword`, `newPassword`. Trenutna sesija dobiva novi ID, a ostale sesije istog računa prestaju vrijediti.

```json
PUT { "currentPassword": "stara-lozinka-123", "newPassword": "nova-lozinka-456" }
204
```
Pogreške: 400 „Trenutna lozinka nije ispravna.”, 400 nova lozinka je prekratka, dulja od 72 bajta ili ista kao stara, 401, 403.

## 2. Javni katalog i rezervacije

### GET /api/services
Ovlasti: javno. Aktivne usluge.
```json
200 [ { "id": 1001, "name": "Muško šišanje", "description": "Klasično šišanje i oblikovanje.", "durationMinutes": 30, "priceEur": 15.00 } ]
```

### GET /api/employees?serviceId={id}
Ovlasti: javno. `serviceId` je opcionalan; bez njega vraća sve aktivne frizere.
```json
200 [ { "id": 1001, "displayName": "Ana Frizer" } ]
```
Pogreška: 400 ako `serviceId` nije pozitivan broj.

### GET /api/availability?employeeId=&serviceId=&date=
Ovlasti: javno. Sva tri parametra su obavezna; `date` je `YYYY-MM-DD`. Uzima u obzir radno vrijeme, odsutnosti i postojeće rezervacije.
```json
200 [ { "startsAt": "2026-12-15T09:00:00+01:00", "endsAt": "2026-12-15T09:30:00+01:00" } ]
```
Pogreške: 400 nedostaje parametar, 404 usluga nije dostupna kod odabranog frizera.

### POST /api/bookings
Ovlasti: javno. Tijelo opisuje [JSON Schema](schemas/booking-request.schema.json).
```json
POST { "employeeId": 1001, "serviceId": 1001, "customerName": "Ana Anić",
       "customerEmail": "ana@example.test", "customerPhone": "+385991234567",
       "startsAt": "2026-12-15T10:00:00+01:00" }
201  { "id": 12, "employeeId": 1001, "serviceId": 1001, "startsAt": "2026-12-15T09:00:00Z",
       "endsAt": "2026-12-15T09:30:00Z", "status": "CONFIRMED",
       "manageToken": "xVd…43 znaka", "manageTokenExpiresAt": "2026-12-15T09:00:00Z" }
```
Pogreške: 400 neispravan ulaz, prošlo vrijeme ili termin izvan radnog vremena; 404 frizer ili usluga; 409 termin je zauzet ili je frizer odsutan. Dva istodobna zahtjeva za isti termin: uspije samo jedan, jer je djelatnik zaključan u transakciji, a baza ima exclusion constraint.

### Upravljanje rezervacijom privatnim tokenom

Token se šalje u JSON tijelu i nikad u URL-u. U bazi je spremljen samo njegov SHA-256 sažetak.

| Metoda i putanja | Tijelo | Uspjeh | Pogreške |
| --- | --- | --- | --- |
| `POST /api/bookings/manage` | `{token}` | 200 rezervacija bez osobnih podataka | 400 format, 404 nepoznat, 410 istekao |
| `POST /api/bookings/manage/availability` | `{token, date}` | 200 slobodni termini | 400, 404, 410 |
| `POST /api/bookings/manage/reschedule` | `{token, startsAt}` | 200 ažurirana rezervacija | 400, 404, 409 zauzeto, 410 |
| `POST /api/bookings/manage/cancel` | `{token}` | 204, poveznica prestaje vrijediti | 400, 404, 410 |

```json
POST /api/bookings/manage { "token": "xVd…" }
200 { "id": 12, "employeeId": 1001, "serviceId": 1001, "employeeName": "Ana Frizer", "serviceName": "Muško šišanje",
      "startsAt": "2026-12-15T09:00:00Z", "endsAt": "2026-12-15T09:30:00Z", "status": "CONFIRMED", "expiresAt": "…" }
```

## 3. Vijesti (javno)

### GET /api/news?q=&categoryId=&page=&size=
Ovlasti: javno. Vraća **samo objavljene** vijesti, najnovije prvo.
Parametri: `q` traži u naslovu, sažetku i tekstu (do 120 znakova), `categoryId` filtrira po kategoriji, `page` je broj stranice od 0, a `size` broj vijesti po stranici (1–20, zadano 20).

```bash
curl "http://localhost:5173/api/news?q=šampon&page=0&size=3"
```
```json
200 { "items": [ { "id": 5, "title": "Kako odabrati pravi šampon", "summary": "…",
                   "category": { "id": 2, "name": "Njega kose" }, "author": "Uredništvo",
                   "createdAt": "…", "updatedAt": "…", "publishedAt": "2026-12-11T13:50:00Z", "hasImage": false } ],
      "hasMore": false }
```
Pretraga bez rezultata vraća `200 {"items": [], "hasMore": false}`. Pogreška: 400 za `page < 0`, `size > 20` ili predug `q`.

### GET /api/news/{id}
Ovlasti: javno. Detalj s `body` (običan tekst), `bodyHtml` (sanitizirani HTML) i `imageAlt`.
Pogreške: 404 vijest ne postoji ili **nije objavljena**, 400 ako `id` nije broj.

### GET /api/news/{id}/image
Ovlasti: javno. `image/png` ili `image/jpeg` s `Cache-Control: no-store` i `X-Content-Type-Options: nosniff`. Pogreška: 404 bez slike ili ako vijest nije objavljena.

### GET /api/news/categories
Ovlasti: javno. Kategorije koje imaju barem jednu objavljenu vijest: `200 [ {"id": 1, "name": "Iz salona"} ]`.

## 4. CMS (urednik i administrator)

Urednik vidi i mijenja samo vijesti kojima je autor. Tuđa vijest za njega ne postoji (404), pa se ne otkriva ni njen sadržaj.

| Metoda i putanja | Ovlasti | Tijelo / parametri | Uspjeh | Pogreške |
| --- | --- | --- | --- | --- |
| `GET /api/cms/categories` | EDITOR, ADMIN | — | 200 sve kategorije | 401, 403 |
| `POST /api/cms/categories` | ADMIN | `{name}` (1–100) | 201 `{id}` | 400, 409 naziv postoji |
| `PUT /api/cms/categories/{id}` | ADMIN | `{name}` | 204 | 400, 404, 409 |
| `DELETE /api/cms/categories/{id}` | ADMIN | — | 204 | 404, **409 kategorija sadrži vijesti** |
| `GET /api/cms/articles` | EDITOR (svoje), ADMIN | `q`, `categoryId`, `page`, `published=true/false` | 200 `{items, hasMore}` uključujući nacrte | 400, 401, 403 |
| `POST /api/cms/articles` | EDITOR, ADMIN | `ArticleInput` | 201 `{id}`, nastaje **nacrt** | 400, 404 kategorija |
| `GET /api/cms/articles/{id}` | vlasnik ili ADMIN | — | 200 detalj | 404 |
| `PUT /api/cms/articles/{id}` | vlasnik ili ADMIN | `ArticleInput` | 204, bilježi `updatedAt` | 400, 404 |
| `PUT /api/cms/articles/{id}/publication` | ADMIN | `{published: true/false}` | 204 objava ili povlačenje | 400, 403, 404 |
| `DELETE /api/cms/articles/{id}` | ADMIN | — | 204 (i slika se briše) | 403, 404 |
| `GET /api/cms/articles/{id}/image` | vlasnik ili ADMIN | — | 200 slika | 404 |
| `PUT /api/cms/articles/{id}/image` | vlasnik ili ADMIN | multipart `file`, `altText` | 204 prijenos ili zamjena | 400, 404, 413 > 2 MB, 415 nije JPEG/PNG |
| `DELETE /api/cms/articles/{id}/image` | vlasnik ili ADMIN | — | 204 | 404 |

`ArticleInput`:
```json
{ "categoryId": 1, "title": "Blagdansko radno vrijeme", "summary": "Kratki sažetak",
  "body": "Običan tekst za pretraživanje", "bodyHtml": "<p>Tekst s <strong>oblikovanjem</strong></p>" }
```
`bodyHtml` se na poslužitelju čisti biblioteka jsoup. Ostaju samo oznake `p, br, div, b, strong, i, em, ul, ol, li, h2, h3, blockquote` i to bez atributa, pa se `<script>`, `onclick` i `style` uklanjaju. Slika se dekodira i ponovno kodira u PNG ili JPEG, pa se metapodaci i eventualni skriveni sadržaj odbacuju. Pohranjuje se u bazu, a ne u datotečni sustav, pa se ne može izvršiti.

```bash
curl -u admin@salon.local:LOZINKA -X PUT http://localhost:5173/api/cms/articles/5/image \
  -F "file=@slika.png;type=image/png" -F "altText=Opis slike"
```

## 5. Administracija (ADMIN)

### Korisnici
| Metoda i putanja | Tijelo / parametri | Uspjeh | Pogreške |
| --- | --- | --- | --- |
| `GET /api/admin/users` | `q`, `role`, `active`, `page` | 200 `{items, hasMore}` (20 po stranici) | 400 nepoznata uloga, 401, 403 |
| `PUT /api/admin/users/{id}/role` | `{role}` | 200 ažurirani korisnik | 400, 403 vlastiti račun, 404 |
| `PUT /api/admin/users/{id}/active` | `{active}` | 200 ažurirani korisnik | 400, 403 vlastiti račun, 404 |

```json
PUT /api/admin/users/3/active { "active": false }
200 { "id": 3, "email": "korisnik@salon.local", "displayName": "Petra Klijentica", "role": "CUSTOMER",
      "active": false, "createdAt": "…", "updatedAt": "…" }
```
Deaktivacija povećava `session_version`, pa se već otvorene sesije tog korisnika poništavaju pri sljedećem zahtjevu (401). Promjena uloge vrijedi odmah. Administrator ne može mijenjati vlastitu ulogu ni status, pa uvijek ostaje barem jedan aktivni administrator.

### Katalog, raspored i odsutnosti
| Metoda i putanja | Tijelo | Uspjeh | Pogreške |
| --- | --- | --- | --- |
| `GET /api/admin/services` | — | 200 sve usluge s `active` | 401, 403 |
| `POST /api/admin/services` | `{name, description, durationMinutes 5–720, priceEur ≥ 0}` | 201 `{id}` | 400 |
| `PUT /api/admin/services/{id}` | isto | 200 | 400, 404 |
| `DELETE /api/admin/services/{id}` | — | 200, usluga se deaktivira (povijest ostaje) | 404 |
| `GET /api/admin/employees` | — | 200 svi frizeri s `active` | 401, 403 |
| `POST /api/admin/employees` | `{displayName}` | 201 `{id}` | 400 |
| `PUT /api/admin/employees/{id}` | `{displayName}` | 200 | 400, 404 |
| `DELETE /api/admin/employees/{id}` | — | 200, frizer se deaktivira | 404 |
| `GET /api/admin/employee-services` | — | 200 `[{employeeId, serviceId}]` | 401, 403 |
| `POST /api/admin/employees/{e}/services/{s}` | — | 200, ponavljanje ne mijenja ništa | 404 |
| `DELETE /api/admin/employees/{e}/services/{s}` | — | 200 | 409 dodjela se koristi u rezervacijama |
| `GET /api/admin/working-hours` | — | 200 `[{employeeId, isoDay, startTime, endTime}]` | 401, 403 |
| `PUT /api/admin/employees/{e}/hours/{day}` | `{startTime: "09:00", endTime: "17:00"}`, `day` 1–7 | 200 | 400, 404 |
| `DELETE /api/admin/employees/{e}/hours/{day}` | — | 200 | 400 |
| `GET /api/admin/absences?employeeId=` | — | 200 odsutnosti | 401, 403 |
| `POST /api/admin/absences` | `{employeeId, startsAt, endsAt, reason}` | 201 `{id}` | 400, 404, 409 postoje rezervacije u razdoblju |
| `DELETE /api/admin/absences/{id}` | — | 200 | 404 |

### Rezervacije i Google Calendar
| Metoda i putanja | Uspjeh | Pogreške |
| --- | --- | --- |
| `GET /api/admin/bookings` | 200 zadnjih 100 rezervacija s osobnim podacima i stanjem kalendara | 401, 403 |
| `PUT /api/admin/bookings/{id}/cancel` | 200 otkazano; događaj se briše iz kalendara | 409 nije aktivna |
| `GET /api/admin/calendar/status` | 200 stanje reda za sinkronizaciju | 401, 403 |

```json
GET /api/admin/bookings
200 [ { "id": 1, "customerName": "Test Klijent", "customerEmail": "test.klijent@example.test", "status": "CONFIRMED",
        "startsAt": "…", "endsAt": "…", "employeeId": 1001, "serviceId": 1001,
        "calendarSyncedAt": "2026-12-13T13:02:39Z", "calendarEventLink": "https://www.google.com/calendar/event?eid=…",
        "calendarPending": false } ]

GET /api/admin/calendar/status
200 { "enabled": true, "pending": 0, "retrying": 0, "lastSuccessAt": "2026-12-13T13:03:01Z",
      "lastError": null, "lastErrorAt": null }
```

## 6. Tekstovi sučelja

`GET /api/site-text` je javan i vraća sve tekstove sučelja kao objekt `{ "ključ": "vrijednost" }`. Tekstovi se uređuju u tablici `site_text`, a dodaju se migracijom.
