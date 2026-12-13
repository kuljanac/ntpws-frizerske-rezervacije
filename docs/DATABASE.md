# Lokalna baza i pokretanje na Windowsu

Za ovaj projekt pripremljena je PostgreSQL baza na adresi `127.0.0.1:55433`.
Podaci se spremaju u `%LOCALAPPDATA%\SalonRezervacije\database`, a alati u
`%LOCALAPPDATA%\SalonRezervacije\tools`.

| Baza | Namjena |
| --- | --- |
| `salon` | Lokalna aplikacija i ručne rezervacije |
| `salon_test` | Backend integracijski testovi |

Aplikacija koristi ulogu `salon`, vlasnika tih baza, bez PostgreSQL superuser,
CREATEDB ili CREATEROLE ovlasti. Uloga `salon_owner` služi pripremi lokalnog
klastera i baza. Povezivanje na bazu koristi SCRAM-SHA-256 i lokalno mrežno sučelje.

## Naredbe

`.salon.cmd` bez argumenta ispisuje sve naredbe: `pokreni`, `zaustavi`, `pripremi`, `prijava` (svi demo računi), `demo` (ponovno učitavanje demo podataka), `kalendar` (Google OAuth), `testovi`, `scenariji`, `provjeri` i `baza`.

## Pokretanje na pripremljenom računalu

Otvori PowerShell u korijenu repozitorija pa pokreni:

```powershell
.\salon.cmd pokreni
```

Otvori [stranicu salona](http://localhost:5173/).
Backend radi na `127.0.0.1:8080`. Skripta pokreće bazu, backend i frontend u
pozadini. Ponovljeno pokretanje koristi već pokrenute procese.

Za administratorsku prijavu pokreni:

```powershell
.\salon.cmd prijava
```

Naredba ispisuje račune `admin@salon.local`, `urednik@salon.local` i `korisnik@salon.local` s lokalnim lozinkama i kopira administratorsku lozinku u međuspremnik.
Lozinke se čuvaju u `settings.clixml` izvan repozitorija, šifrirane Windows DPAPI
mehanizmom za korisnika koji je pripremio okruženje. Drugi Windows korisnik mora
pripremiti vlastito okruženje.

Za zaustavljanje:

```powershell
.\salon.cmd zaustavi
```

Ova naredba zaustavlja procese koje je pokrenula skripta i lokalni PostgreSQL.
Podaci ostaju na disku.

## Prva priprema na drugom Windows računalu

Preduvjeti su PowerShell 7, internet i Windows x64. U PowerShellu 7 pokreni:

```powershell
.\scripts\Setup-Local.ps1
.\salon.cmd pokreni
```

Skripta preuzima prijenosne alate PostgreSQL 17, Java 17, Maven i Node.js u
lokalnu mapu korisnika. Arhive provjerava kontrolnim zbrojevima izdavača.
Nije potrebna instalacija Windows servisa ni Docker.

Za rad na drugom paru portova promijeni `BackendPort` i `FrontendPort` u lokalnim
postavkama prije pokretanja. Skripta usklađuje Vite proxy i
`SALON_FRONTEND_ORIGIN` s odabranim portovima.

Priprema kreira baze ako još ne postoje, gradi backend i frontend te sprema
lokalne vjerodajnice. Pri pokretanju backend primjenjuje Flyway migracije.
Početne usluge, frizeri i radno vrijeme dodaju se samo kada su oba kataloga prazna.

Nakon promjene izvornog koda osvježi build:

```powershell
.\salon.cmd zaustavi
.\salon.cmd pripremi
.\salon.cmd pokreni
```

## Tekstovi sučelja

Flyway migracije V8 i V9 dodaju početne tekstove u tablicu `site_text`.
Frontend ih dohvaća s `GET /api/site-text` pri otvaranju stranice.
Za izmjenu postojećeg teksta zadrži ključ i ažuriraj vrijednost, pa osvježi stranicu.

```sql
UPDATE site_text
SET text_value = 'Naše usluge'
WHERE text_key = 'admin.usluge';
```


## Provjera rezervacija

Dok je aplikacija pokrenuta:

```powershell
.\salon.cmd provjeri
```

Provjera koristi stvarni javni API i izravno čita PostgreSQL nakon operacija.
Kreira probnu rezervaciju, provjerava zabranu dvostrukog upisa, mijenja termin,
otkazuje rezervaciju i provjerava da se termin ponovno nudi. Također provjerava
odbijanje isteklog tokena. Probni zapisi s izmišljenim kontaktima ostaju vidljivi
u administraciji kao otkazani.

Za backend testove, uključujući istodobne pokušaje rezerviranja:

```powershell
.\salon.cmd testovi
```

Ti testovi koriste `salon_test`.

## Izravan pregled baze

```powershell
.\salon.cmd baza
```

Otvara se `psql` s već postavljenom vezom i prijavom. Primjeri upita:

```sql
SELECT current_database(), current_user;

SELECT id, customer_name, starts_at, ends_at, status
FROM appointments
ORDER BY id DESC
LIMIT 20;

SELECT id, name, duration_minutes, price_eur
FROM services;

SELECT version, success
FROM flyway_schema_history
ORDER BY installed_rank;
```

Za izlaz upiši `\q`. Zapisi rada su u
`%LOCALAPPDATA%\SalonRezervacije\logs`. Za sigurnosnu kopiju baze može se koristiti
`pg_dump` iz iste mape PostgreSQL alata.
