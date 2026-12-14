# Tok demonstracije za obranu

Prije obrane:

1. Dvoklik na `salon.cmd` (ili `.\salon.cmd`): pokreće sve, otvara stranicu i pgAdmin te ispisuje demo račune.
2. Ako je refresh token stariji od 7 dana (Google aplikacija u načinu Testing), izdaj novi i spremi ga naredbom `.\salon.cmd kalendar`, pa ponovno pokreni aplikaciju.
3. Otvori Google Calendar testnog kalendara u drugoj kartici.
4. Kontrolno pokreni `.\salon.cmd scenariji`; mora završiti s 0 neuspjelih.

| # | Što pokazati (zahtjev iz uputa) | Kako | Što objasniti |
| --- | --- | --- | --- |
| 1 | Javni dio | Početna s izdvojenim vijestima, Novosti: filtar po kategoriji, pretraga („šampon”, pa pojam bez rezultata), straničenje, detalj vijesti; O projektu | Podaci dolaze iz `GET /api/news`. Neobjavljene vijesti ne postoje za javni API (404). |
| 2 | Rezervacija i vanjski servis | Rezerviraj termin, otvori Google Calendar (događaj se pojavi), zatim administracija → Rezervacije → **Otvori događaj** | Transakcija upisuje rezervaciju i red; radnik zove Google API s vremenskim ograničenjem i sprema `htmlLink`. |
| 3 | Obrada pogreške | Pogrešna prijava; registracija s neispravnim e-mailom (poruka uz polje); termin koji je u međuvremenu zauzet (409) | Jedinstveni JSON `{status, message, timestamp}`, bez internih detalja. |
| 4 | Prijava različitih uloga | Urednik → CMS (vidi samo svoje vijesti); administrator → Administracija i CMS; korisnik → Moj profil | Sesijski kolačić, novi ID sesije, CSRF token u zaglavlju `X-XSRF-TOKEN`. |
| 5 | Upravljanje vijestima | Urednik: nova vijest (podebljano, popis), slika, spremi nacrt. Administrator: objavi, povuci, obriši uz potvrdu | Sanitizacija HTML-a (jsoup); slika se dekodira i ponovno kodira; autor, izrada i izmjena se bilježe. |
| 6 | Kategorije | CMS → Kategorije: dodaj, preimenuj, pokušaj obrisati korištenu (409) | Strani ključ bez kaskade. |
| 7 | Korisnici i ograničenja | Administracija → Korisnici: korisnika promoviraj u urednika, deaktiviraj ga dok je prijavljen u drugom pregledniku | `AccountStatusFilter` i `session_version`: otvorena sesija odmah prestaje vrijediti. |
| 8 | Vlastiti API | `curl -u admin@salon.local:LOZINKA http://localhost:5173/api/admin/users`, zatim isti poziv bez `-u` (401) i kao urednik (403) | HTTP Basic za API klijente; OpenAPI i JSON Schema (`npm run check:api`). |
| 9 | Baza i kod | pgAdmin: server „Atelje (lokalno)” → baza `salon` → Schemas → public → Tables (npr. `appointments`, `google_calendar_queue`); desni klik na bazu → **ERD For Database**. ER dijagram, migracije V1–V13, `demo_seed.sql`; struktura paketa `booking`, `cms`, `admin`, `security`, `calendar` | Exclusion constraint protiv dvostrukih termina, pravila brisanja, transakcije. |
| 10 | Mobilni prikaz | DevTools, širina 390 px | Responzivni CSS bez okvira. |

## Tok podataka (primjer za objašnjenje)

Klik na **Objavi** u CMS-u radi sljedeće:

1. React šalje `PUT /api/cms/articles/{id}/publication` s kolačićem sesije i zaglavljem `X-XSRF-TOKEN`.
2. Spring Security provjeri CSRF token, učita sesiju, a `AccountStatusFilter` u bazi provjeri je li račun aktivan i s kojom ulogom.
3. Pravilo `hasRole("ADMIN")` propušta zahtjev; urednik bi ovdje dobio 403.
4. `CmsController` poziva `NewsService.setPublication`, koji pripremljenim upitom postavlja `published_at`.
5. Odgovor je 204, a React osvježava popis. Javni `GET /api/news` sada vraća vijest.

Privatna poveznica rezervacije prikazuje se nakon potvrde i može se kopirati. Slanje e-mailom i zaštita javnih obrazaca od botova izvan su opsega lokalne demonstracije.
