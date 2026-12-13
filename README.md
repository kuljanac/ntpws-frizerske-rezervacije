# Atelje – rezervacije frizerskih usluga

Semestralni projekt iz kolegija **Napredno web projektiranje web servisa** (TVZ, 2026./2027.).
Tim: **Marino Kuljanac** i **Tomislav Vrhoski**. [Plan i podjela zadataka](docs/PLAN.md)

## Problem i korisnici

Mali frizerski salon termine dogovara telefonom, pa klijenti ne vide slobodna vremena, a salon ručno pazi na preklapanja i godišnje odmore. Atelje omogućuje:

- **posjetiteljima** da vide usluge, cijene, frizere i slobodne termine, rezerviraju termin te ga promijene ili otkažu privatnom poveznicom, bez računa;
- **registriranim korisnicima** da uređuju vlastiti profil i lozinku;
- **urednicima** da pišu obavijesti salona (akcije, radno vrijeme, savjeti);
- **administratoru** da vodi katalog, raspored, odsutnosti, rezervacije, vijesti, kategorije i korisničke račune.

Svaka rezervacija automatski se upisuje u **Google Calendar** salona. Taj kalendar je vanjski servis projekta.

## Što aplikacija sadrži (prema uputama)

| Zahtjev | Gdje |
| --- | --- |
| Javni dio: početna s izdvojenim vijestima, popis i detalj vijesti, filtar po kategoriji, pretraga, straničenje, o projektu, prijava, registracija, profil | React, `frontend/src` (`booking.jsx`, `news.jsx`, `auth.jsx`, `project.jsx`) |
| CMS: dodavanje, pretraga, uređivanje, kategorija, uređivač obogaćenog teksta, slika (prijenos, zamjena, uklanjanje), nacrt, objava, povlačenje, brisanje uz potvrdu, autor i vremena | `/cms`, `CmsController`, `NewsService` |
| Zasebna administracija kategorija; kategorija s vijestima ne može se obrisati | CMS → Kategorije, 409 |
| Uloge Posjetitelj, Registrirani korisnik, Urednik, Administrator; pregled korisnika, promjena uloge, aktivacija i deaktivacija | Administracija → Korisnici, `AdminUserController` |
| Registracija, prijava, odjava, promjena lozinke; deaktivacija prekida već otvorene sesije | `AuthController`, `AccountStatusFilter` |
| Relacijska baza, migracije, testni podaci, ER dijagram, transakcije | PostgreSQL + Flyway (`backend/src/main/resources/db/migration`), [ER dijagram](docs/ER_DIAGRAM.md), [demo podaci](docs/demo_seed.sql) |
| Vlastiti REST API (JSON), statusni kodovi, straničenje, filtriranje, ovlasti, JSON Schema | [API dokumentacija](docs/API.md), [OpenAPI](docs/openapi.yaml), [JSON Schema](docs/schemas/booking-request.schema.json) |
| Aplikacija stvarno koristi API | Cijeli React frontend radi isključivo preko `/api` |
| Vanjski API s obradom pogrešaka, vremenskim ograničenjem i prikazom zadnjeg uspješnog dohvaćanja | Google Calendar API, [opis integracije](docs/GOOGLE_CALENDAR.md) |
| Testiranje uspješnih i neuspješnih scenarija | [Pregled provedenih testova](docs/TESTING.md) |
| Snimke zaslona | [docs/screenshots](docs/screenshots) |

## Tehnologije i verzije

| Dio | Tehnologija | Verzija |
| --- | --- | --- |
| Backend | Java (Eclipse Temurin), Spring Boot (Web, Security, JDBC, Validation), Flyway | Java 17, Spring Boot 3.5.7 |
| Sanitizacija HTML-a | jsoup | 1.24.1 |
| Baza | PostgreSQL s ekstenzijom `btree_gist` | 15 ili noviji (lokalno 17.12) |
| Build backenda | Maven | 3.9 ili noviji (lokalno 3.9.11) |
| Frontend | React, React Router, Luxon, Vite | React 19, Vite 8 |
| Alati frontenda | Node.js i npm; Playwright, Ajv i swagger-parser za provjere | Node.js 20.19+, 22.12+ ili 24 (lokalno 24.22.3) |
| Vanjski servis | Google Calendar API v3, OAuth 2.0 refresh token | — |

Sve ovisnosti s točnim verzijama nalaze se u [`backend/pom.xml`](backend/pom.xml) i [`frontend/package.json`](frontend/package.json), a zaključane verzije frontenda u `package-lock.json`. Docker nije potreban.

### Upute traže PHP, a backend je u Javi

Backend je napisan u Javi (Spring Boot). U tablici su sigurnosni zahtjevi iz uputa i njihovi ekvivalenti u ovom projektu:

| Zahtjev iz uputa | Izvedba |
| --- | --- |
| `password_hash()` / `password_verify()` | `BCryptPasswordEncoder.encode()` / `matches()` (BCrypt, kao `PASSWORD_DEFAULT`) |
| Pripremljeni upiti i vezanje parametara | `JdbcTemplate` i `NamedParameterJdbcTemplate` s parametrima `?` i `:ime` |
| `session_regenerate_id()` nakon prijave | `request.changeSessionId()` u `AuthController.login` |
| Sigurno završavanje sesije | `POST /api/auth/logout` poništava sesiju i briše kolačić |
| CSRF zaštita uz kolačiće | Spring Security `CookieCsrfTokenRepository`, zaglavlje `X-XSRF-TOKEN` |
| Sanitizacija HTML-a iz uređivača | jsoup `Safelist` s dopuštenim oznakama bez atributa |
| Provjera vrste i veličine datoteke; onemogućeno izvršavanje | Dekodiranje slike (ImageIO), ograničenje 2 MB i 8 MP, ponovno kodiranje, spremanje u bazu |

## Pokretanje na Windowsu (preporučeno)

Preduvjeti: Windows 10 ili 11 (x64), PowerShell 7 i internet za prvu pripremu. Instalacija servisa nije potrebna.

```powershell
.\scripts\Setup-Local.ps1     # prvi put: preuzima PostgreSQL 17 (s pgAdminom), Javu 17, Maven i Node.js u %LOCALAPPDATA%\SalonRezervacije
.\salon.cmd                   # sve odjednom; isto radi i dvoklik na salon.cmd
```

`salon.cmd` bez naredbe ponovno izgradi aplikaciju ako se kod promijenio, pokrene bazu, backend i frontend, otvori stranicu u pregledniku i pgAdmin s bazom te ispiše demo račune i lozinku baze.

Aplikacija je na **http://localhost:5173**, a backend na `127.0.0.1:8080`. Pri prvom pokretanju Flyway izvodi migracije, backend kreira demo račune, a skripta učitava demo podatke.

| Naredba | Djelovanje |
| --- | --- |
| `.\salon.cmd` ili `.\salon.cmd sve` | Izgradnja po potrebi, pokretanje svega, preglednik, pgAdmin i ispis računa |
| `.\salon.cmd pokreni` / `zaustavi` | Pokretanje i zaustavljanje baze, backenda i frontenda |
| `.\salon.cmd pgadmin` | pgAdmin sa serverom „Atelje (lokalno)” (baza `salon`); lozinku baze kopira u međuspremnik. Ima vlastite postavke i ne dira instalirani pgAdmin |
| `.\salon.cmd pripremi` | Ponovna izgradnja backenda i frontenda nakon promjene koda |
| `.\salon.cmd prijava` | Demo računi (administrator, urednik, registrirani korisnik) s lokalnim lozinkama |
| `.\salon.cmd demo` | Ponovno učitavanje demo podataka; postojeće zapise ne mijenja |
| `.\salon.cmd kalendar` | Unos Google OAuth podataka (šifrirano spremanje izvan repozitorija) |
| `.\salon.cmd testovi` | Backend testovi na bazi `salon_test` |
| `.\salon.cmd scenariji` | Obavezni testni scenariji nad pokrenutom aplikacijom |
| `.\salon.cmd provjeri` | Provjera rezervacija nad stvarnom bazom |
| `.\salon.cmd baza` | `psql` konzola baze `salon` |

Lozinke baze i demo računa generiraju se pri pripremi. Spremaju se u `%LOCALAPPDATA%\SalonRezervacije\settings.clixml`, šifrirane Windows DPAPI-jem za trenutnog korisnika. Nisu u repozitoriju, a pristupni podaci za ocjenjivanje predaju se kroz LMS. Više u [docs/DATABASE.md](docs/DATABASE.md).

## Ručno pokretanje (bilo koji operacijski sustav)

1. Pokreni PostgreSQL 15+ i kreiraj bazu i korisnika prema [uputama za backend](docs/BACKEND_SETUP.md).
2. Postavi varijable okoline (imena su u [`.env.example`](.env.example)):

   | Varijabla | Značenje |
   | --- | --- |
   | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | Veza na bazu, npr. `jdbc:postgresql://localhost:5432/salon` |
   | `SALON_ADMIN_EMAIL`, `SALON_ADMIN_PASSWORD` | Administrator koji se kreira pri pokretanju (lozinka od 12 znakova do 72 bajta) |
   | `SALON_EDITOR_*`, `SALON_USER_*` | Opcionalni demo urednik i registrirani korisnik |
   | `SALON_FRONTEND_ORIGIN` | Adresa frontenda za CORS, zadano `http://localhost:5173` |
   | `SALON_COOKIE_SECURE` | `true` na HTTPS instalaciji (kolačić sesije samo preko HTTPS-a) |
   | `GOOGLE_CALENDAR_*` | Uključivanje i OAuth podaci kalendara, vidi [upute](docs/GOOGLE_CALENDAR.md) |

3. Backend: `cd backend && mvn spring-boot:run`. Flyway primjenjuje migracije V1–V13.
4. Demo podaci: nakon prvog pokretanja backenda izvedi `psql -f docs/demo_seed.sql` nad bazom `salon`.
5. Frontend: `cd frontend && npm ci && npm run dev`. Vite prosljeđuje `/api` na backend; drukčiji port postavi varijablom `SALON_API_TARGET`.

## Korisničke uloge

| Uloga | Tko | Ovlasti |
| --- | --- | --- |
| Posjetitelj | Svatko bez prijave | Pregled usluga, frizera, termina i objavljenih vijesti; rezervacija i upravljanje vlastitom rezervacijom privatnom poveznicom; registracija |
| Registrirani korisnik (`CUSTOMER`) | Svatko tko se registrira | Uz to: profil (prikazno ime), promjena lozinke, odjava |
| Djelatnik (`EMPLOYEE`) | Dodjeljuje administrator | Trenutno iste ovlasti kao registrirani korisnik; uloga je pripremljena za raspored djelatnika |
| Urednik (`EDITOR`) | Dodjeljuje administrator | Izrada i uređivanje **vlastitih** vijesti i slika (nacrti); tuđe vijesti ne vidi |
| Administrator (`ADMIN`) | Kreira se pri instalaciji | Sve vijesti (objava, povlačenje, brisanje), kategorije, katalog, raspored, odsutnosti, rezervacije, korisnici i uloge, stanje kalendara |

Registracija uvijek dodjeljuje `CUSTOMER`. Polje `role` poslano pri registraciji ili u profilu se zanemaruje. Administrator ne može promijeniti vlastitu ulogu ni deaktivirati sebe. Ovlasti se provjeravaju na poslužitelju za svaku rutu i svaki zapis, a skrivanje gumba u sučelju samo je pomoć korisniku.

## Sigurnost

- Lozinke se spremaju kao BCrypt hash. Lozinka mora imati najmanje 12 znakova i najviše 72 bajta.
- Svi SQL upiti su pripremljeni, s vezanim parametrima.
- Ulaz se provjerava na poslužitelju (Bean Validation i poslovna pravila), neovisno o provjeri u pregledniku.
- XSS: React escapira izlaz, a HTML vijesti sanitizira jsoup prije spremanja.
- Prijava radi preko sesijskog kolačića (HttpOnly, SameSite=Lax). Nakon prijave mijenja se identifikator sesije, a odjava poništava sesiju.
- Svaki zahtjev koji mijenja podatke iz preglednika nosi CSRF token.
- Deaktivacija računa i promjena lozinke odmah poništavaju ostale otvorene sesije (`session_version`).
- Prenesene slike provjeravaju se po stvarnom sadržaju, ne po nastavku: dekodiraju se, ograničene su na 2 MB i 8 MP, ponovno se kodiraju i spremaju u bazu.
- Pogreške imaju jedinstven JSON oblik bez SQL-a, stack tracea i internih putanja. Detalji se zapisuju samo u log poslužitelja.
- Tajne (baza, demo računi, Google OAuth) čuvaju se izvan repozitorija i frontenda. Spring Security postavlja sigurnosna zaglavlja (`X-Content-Type-Options`, `X-Frame-Options`, `Cache-Control`).
- Na javnoj instalaciji obavezan je HTTPS (`SALON_COOKIE_SECURE=true`). Lokalna demonstracija radi preko `localhost`.

## Vanjski servis: Google Calendar

Potvrđena rezervacija sprema se u PostgreSQL red u istoj transakciji. Pozadinski radnik zatim poziva Google Calendar API: kreira ili ažurira događaj, a pri otkazivanju ga briše. Iz JSON odgovora čita `id` (provjera ispravnosti) i `htmlLink`, a poveznicu na događaj prikazuje u administraciji. Zahtjevi imaju vremensko ograničenje (3 s za spajanje, 4 s za čitanje). Neuspjeh ili odgovor bez očekivanog polja ostavlja zapis u redu i pokušava ponovno s rastućim razmakom. Administrator vidi broj ponovnih pokušaja, zadnju pogrešku i vrijeme zadnje uspješne sinkronizacije. Sam salon radi i kad Google nije dostupan. [Postavljanje i demonstracija](docs/GOOGLE_CALENDAR.md)

## Testiranje

```powershell
.\salon.cmd testovi            # 30 backend testova na stvarnoj PostgreSQL bazi
.\salon.cmd scenariji          # 32 obavezna scenarija nad pokrenutom aplikacijom
cd frontend; npm test; npm run check:api
```

Rezultati s očekivanim i dobivenim ishodom: [docs/TESTING.md](docs/TESTING.md). GitHub Actions pokreće backend testove na svaki push.

## Dokumentacija

- [API dokumentacija](docs/API.md) i [OpenAPI](docs/openapi.yaml)
- [ER dijagram i pravila brisanja](docs/ER_DIAGRAM.md), [model podataka](docs/DATA_MODEL.md)
- [Google Calendar integracija](docs/GOOGLE_CALENDAR.md)
- [Pregled testova](docs/TESTING.md) i [tok demonstracije za obranu](docs/DEMO.md)
- [Lokalna baza i naredbe](docs/DATABASE.md), [ručno postavljanje backenda](docs/BACKEND_SETUP.md)
- [Plan, podjela rada i napredak](docs/PLAN.md), [tjedni plan](docs/PLAN_3_TJEDNA.md)

## Snimke zaslona

| | |
| --- | --- |
| ![Početna](docs/screenshots/01-pocetna.png) Početna s izdvojenim vijestima | ![Novosti](docs/screenshots/02-novosti.png) Novosti s filtrima |
| ![Korisnici](docs/screenshots/08-admin-korisnici.png) Administracija korisnika | ![CMS](docs/screenshots/14-cms-urednik-nova-vijest.png) Urednik piše vijest |
| ![Google Calendar](docs/screenshots/10-admin-google-calendar.png) Stanje Google Calendara | ![Mobilni prikaz](docs/screenshots/16-mobilni-pocetna.png) Mobilni prikaz |

Sve snimke su u [docs/screenshots](docs/screenshots), a ponovno se snimaju naredbom `pwsh scripts/Capture-Screenshots.ps1`.

## Korištenje AI alata

Korišteni alati i svrha:

- **Claude (Claude Code)**: usporedba projekta sa zahtjevima iz uputa, izrada sesijske prijave s CSRF zaštitom, administracije korisnika, statusa Google Calendara, testnih scenarija i dijela dokumentacije.

Generirani kod pregledali smo, pokrenuli i provjerili testovima (vidi [TESTING.md](docs/TESTING.md)). U AI alate nismo unosili stvarne osobne podatke klijenata. Odgovornost za predani kod i dokumentaciju je naša.

## Napomene

- Ne dodavati `.env`, lozinke, tokene ni osobne podatke u Git (`.gitignore` ih isključuje).
- Fotografija interijera: [Unsplash](https://images.unsplash.com/photo-1560066984-138dadb4c035), [licenca](https://unsplash.com/license).
