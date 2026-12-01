# REST API – ugovor za React i backend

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
Profil uključuje `displayName`, koji je `null` dok se ne podesi. `PUT /api/auth/me`
s tijelom `{"displayName":"Ana Urednica"}` mijenja samo prikazno ime vlastitog
računa i vraća ažurirani profil. Neispravno ime vraća 400, a izostanak prijave 401.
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

## Samostalno upravljanje rezervacijom

`POST /api/bookings` pri uspjehu uz postojeća polja vraća `manageToken` i
`manageTokenExpiresAt`. Token je nasumična vrijednost od 256 bita. Baza
pohranjuje njegov SHA-256 sažetak, a odgovor s tokenom se ne predmemorira.
Poveznica je valjana najviše sedam dana od rezerviranja i najkasnije do početka
prvotnog termina. Pomak termina na raniji datum ili sat može dodatno skratiti
istek. Rezervacije nastale prije migracije V4 nemaju poveznicu.

| Metoda | Ruta | JSON tijelo | Rezultat |
| --- | --- | --- | --- |
| POST | `/api/bookings/manage` | `{token}` | Rezervacija bez osobnih podataka klijenta |
| POST | `/api/bookings/manage/availability` | `{token, date}` | Termini za istu uslugu i frizera uz izuzeće trenutne rezervacije |
| POST | `/api/bookings/manage/reschedule` | `{token, startsAt}` | Ažurirani termin uz istu provjeru rasporeda kao pri novoj rezervaciji |
| POST | `/api/bookings/manage/cancel` | `{token}` | 204 i poveznica odmah prestaje vrijediti |

Klijent šalje token u JSON tijelu. React ga preuzima iz fragmenta poveznice
i briše iz adresne trake. Pogrešan format daje 400, nepoznat token daje 404,
istekao token ili neaktivna rezervacija daju 410, a konflikt termina daje 409.
Promjena termina ne produljuje valjanost poveznice. Nema slanja poveznice e-mailom.

## Novosti i CMS

Javne rute su `GET /api/news`, `GET /api/news/{id}` i `GET /api/news/categories`.
Vraćaju samo objavljene vijesti i kategorije s javnim vijestima. Popis ima
`{items, hasMore}` i prihvaća `q`, `categoryId` i `page` (od 0, najviše 20
zapisa po stranici). Pretražuje naslov, sažetak i tekst.

CMS rute zahtijevaju HTTP Basic s ulogom `EDITOR` ili `ADMIN`.
Urednik radi s vlastitim vijestima i slikama te može dohvatiti popis kategorija.
Administrator ima pristup svim vijestima i upravlja kategorijama, objavom i
brisanjem vijesti. Pristup tuđem zapisu iz uredničkog CMS-a vraća 404.

| Metoda | Ruta | Djelovanje |
| --- | --- | --- |
| GET, POST | `/api/cms/categories` | Popis ili nova kategorija s `{name}` |
| PUT, DELETE | `/api/cms/categories/{id}` | Preimenovanje ili brisanje nekorištene kategorije |
| GET, POST | `/api/cms/articles` | Popis sa spomenutim parametrima i opcionalnim `published=true/false`, ili unos nacrta |
| GET, PUT, DELETE | `/api/cms/articles/{id}` | Čitanje, uređivanje ili brisanje vijesti |
| PUT | `/api/cms/articles/{id}/publication` | `{published: true}` objavljuje, `{published: false}` vraća u nacrt |
| GET, PUT, DELETE | `/api/cms/articles/{id}/image` | Pregled, prijenos ili zamjena i uklanjanje slike |
| GET | `/api/news/{id}/image` | Slika objavljene vijesti ili 404 |

Za unos i izmjene vijesti koriste se `categoryId`, `title`, `summary` i `body`.
Opcionalni `bodyHtml` prima obogaćeni tekst iz uređivača. Backend zadržava
dozvoljene oznake bez atributa i iz njih izdvaja običan tekst za pretraživanje.
Starije vijesti zadržavaju običan tekst. Uz vijesti bez pridruženog javnog imena
prikazuje se „Uredništvo”. API vraća `author`, `createdAt`, `updatedAt`,
`publishedAt`, `hasImage` i na detalju `imageAlt`.

Kreiranje vraća 201 s `{id}`, promjena i brisanje vraćaju 204. Brisanje korištene
kategorije daje 409. Prijenos slike koristi multipart polja `file` i `altText`.
Backend prihvaća JPEG ili PNG do 2 MB i 8 megapiksela, ponovno kodira piksele
i sprema rezultat u bazu. Prevelika datoteka vraća 413, a neispravna vrsta 415.

## Google Calendar

`GET /api/admin/calendar/status` vraća `{enabled, pending, retrying}`
administratoru. `retrying` je podskup zapisa `pending`. Za uključivanje
sinkronizacije vidi [Google OAuth upute](GOOGLE_CALENDAR.md).

**Napomena za frontend:** lista slobodnih termina može zastarjeti. Nakon HTTP 409 ponovno učitati `/api/availability`.
