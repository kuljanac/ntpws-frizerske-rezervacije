# Pregled provedenih testova

Zadnje izvođenje: **13. 12. 2026.**, Windows 11, Java 17, PostgreSQL 17, Node.js 24, Microsoft Edge.
Svi testovi koriste izmišljene podatke (`@example.test`, `@salon.local`).

| Vrsta | Naredba | Rezultat |
| --- | --- | --- |
| Backend testovi (JUnit, MockMvc, stvarna PostgreSQL baza `salon_test`) | `.\salon.cmd testovi` | 30 testova, 0 pogrešaka |
| Obavezni scenariji nad pokrenutom aplikacijom (HTTP prema stvarnom API-ju) | `.\salon.cmd scenariji` | 32 scenarija, 0 neuspjelih |
| Rezervacija, dvostruki upis, promjena, otkazivanje i istek tokena, uz provjeru u bazi | `.\salon.cmd provjeri` | 5 provjera, sve prolaze |
| OpenAPI ugovor i JSON Schema (valjan i nevaljan primjer) | `npm run check:api` u mapi `frontend` | 41 putanja; valjan primjer prihvaćen, nevaljan odbijen |
| Frontend jedinični testovi (vremenska zona, ljetno vrijeme) | `npm test` u mapi `frontend` | 4 testa prolaze |
| Preglednički E2E (Playwright, Edge): rezervacija na mobitelu, poruke uz prazna polja, potvrde u prozoru aplikacije (odustajanje i potvrda), administracija, registracija i CMS | `npm run test:e2e` uz backend na bazi `salon_test` | 3 testa prolaze |
| Pregled u pregledniku (desktop i mobilni) | `pwsh scripts/Capture-Screenshots.ps1` | 17 snimki u [screenshots](screenshots/) |
| Kontinuirana integracija | GitHub Actions, [backend-tests.yml](../.github/workflows/backend-tests.yml) | `mvn test` uz PostgreSQL na svaki push |

## Obavezni scenariji iz uputa

| # | Scenarij | Očekivano | Dobiveno | Kako je provjereno |
| --- | --- | --- | --- | --- |
| 1 | Registracija s valjanim podacima | 201, uloga CUSTOMER | 201, uloga CUSTOMER | scenariji, `AccountIntegrationTest` |
| 2 | Registracija s nevaljanim podacima | 400 i poruka uz polje | 400 „Neispravan zahtjev”; u sučelju „Unesite valjanu e-mail adresu…” | scenariji, snimka 06 |
| 3 | Registracija postojeće e-mail adrese | 409 | 409 „E-mail je već registriran” (i za VELIKA slova) | scenariji, `AccountIntegrationTest` |
| 4 | Prijava s ispravnom i pogrešnom lozinkom | 200 / 401 | 200 s ulogom; 401 „Pogrešan e-mail ili lozinka.” | scenariji, preglednik |
| 5 | Pristup administraciji bez prijave | 401 na API-ju, preusmjerenje u sučelju | 401 „Prijavite se za nastavak.”; `/admin` vodi na prijavu | scenariji, snimka 07 |
| 6 | Urednik mijenja tuđu vijest | Odbijeno | 404, tuđi zapis se ne otkriva; objava 403 | scenariji, `NewsIntegrationTest` |
| 7 | Korisnik mijenja vlastitu ulogu | Odbijeno | `role` u profilu se zanemaruje (ostaje CUSTOMER); admin API 403 | scenariji, `AccountIntegrationTest` |
| 8 | Stvaranje, uređivanje, objava i brisanje vijesti | 201, 204, 204, 204 | 201, 204, 204, 204; povlačenje i ponovni dohvat 404 | scenariji, `NewsIntegrationTest` |
| 9 | Javni dohvat neobjavljene vijesti | 404 | 404 „Vijest nije pronađena” (i slika nacrta 404) | scenariji, `NewsIntegrationTest` |
| 10 | Pretraživanje bez rezultata | 200, prazan popis i poruka | 200, 0 vijesti; „Nema vijesti za odabrane filtre” | scenariji, snimka 04 |
| 11 | API zahtjev s nevaljanim podacima | 400 | 400 „Neispravan zahtjev” (rezervacija bez polja, `size=500`) | scenariji, `BookingControllerTest` |
| 12 | API zahtjev bez potrebnih ovlasti | 403 | 403 „Nemate ovlasti za ovu radnju.” | scenariji, `NewsIntegrationTest` |
| 13 | Dohvat nepostojećeg zapisa | 404 | 404 s JSON porukom | scenariji |
| 14 | Nedostupnost vanjskog API-ja | Rezervacija uspije, sinkronizacija se ponavlja, administrator vidi pogrešku | Simulirani HTTP 503 i odgovor bez ID-a: zapis ostaje u redu, bilježi se `last_error`, slijedi ponovni pokušaj | `CalendarSyncIntegrationTest`, kartica Google Calendar |
| 15 | Prijenos nedopuštene datoteke | 415 | PHP kod s nastavkom `.png` daje 415 „Odaberite valjanu JPEG ili PNG sliku”; > 2 MB daje 413 | scenariji, `NewsIntegrationTest` |
| 16 | Prikaz na mobilnom uređaju | Čitljiv raspored bez vodoravnog pomicanja | Navigacija u dva reda, kartice jedna ispod druge | snimke 16 i 17 (390 px) |

## Dodatni sigurnosni scenariji

| Scenarij | Očekivano | Dobiveno |
| --- | --- | --- |
| Prijava ili izmjena bez CSRF tokena | 403 | 403 „Sigurnosni token nije valjan…” |
| Identifikator sesije nakon prijave | Mijenja se | Mijenja se (`AccountIntegrationTest`) |
| Odjava, zatim zahtjev s istim kolačićem | 401 | 401 |
| Deaktivacija dok je korisnik prijavljen | Otvorena sesija prestaje vrijediti | 401 na sljedećem zahtjevu; nova prijava 403 „Račun je deaktiviran.” |
| Promjena lozinke | Druge sesije odjavljene, trenutna ostaje | Druga sesija 401, trenutna 200; stara lozinka 401 |
| Promjena uloge | Vrijedi odmah | Kupac promoviran u urednika odmah otvara CMS bez ponovne prijave |
| Administrator mijenja vlastiti račun | Odbijeno | 403 „Ne možete mijenjati ulogu ni status vlastitog računa.” |
| `<script>` u tekstu vijesti | Uklonjen | Javni `bodyHtml` sadrži samo `<p>` i `<strong>` |
| Brisanje kategorije s vijestima | 409 | 409 „Kategorija se koristi u vijestima” |
| Dva istodobna zahtjeva za isti termin | Uspije samo jedan | Jedan 201, drugi 409 (`BookingIntegrationTest`) |
| Otkazivanje dok se događaj upravo sprema u Google Calendar | Otkazivanje pričeka sinkronizaciju, bez pogreške | Obje operacije uspiju, otkazivanje se ponovno stavlja u red; bez ispravka PostgreSQL javlja *deadlock* (`CalendarSyncConcurrencyTest`) |
## Ispis zadnjeg izvođenja `.\salon.cmd scenariji`

| Scenarij | Očekivano | Dobiveno | Prošlo |
| --- | --- | --- | --- |
| Registracija s valjanim podacima | HTTP 201 | HTTP 201 | DA |
| Registracija s nevaljanim e-mailom | HTTP 400 | HTTP 400 - Neispravan zahtjev | DA |
| Registracija s prekratkom lozinkom | HTTP 400 | HTTP 400 - Neispravan zahtjev | DA |
| Registracija postojeće e-mail adrese | HTTP 409 | HTTP 409 - E-mail je već registriran | DA |
| Prijava s pogrešnom lozinkom | HTTP 401 | HTTP 401 - Pogrešan e-mail ili lozinka. | DA |
| Prijava bez CSRF tokena | HTTP 403 | HTTP 403 - Sigurnosni token nije valjan. Osvježite stranicu i pokušajte ponovno. | DA |
| Prijava s ispravnom lozinkom | HTTP 200 | HTTP 200 (uloga CUSTOMER) | DA |
| Pristup administraciji bez prijave | HTTP 401 | HTTP 401 - Prijavite se za nastavak. | DA |
| Korisnik šalje role=ADMIN u vlastitom profilu | uloga ostaje CUSTOMER | HTTP 200, uloga CUSTOMER | DA |
| Korisnik mijenja ulogu kroz admin API | HTTP 403 | HTTP 403 - Nemate ovlasti za ovu radnju. | DA |
| API zahtjev bez potrebnih ovlasti (korisnik dodaje kategoriju) | HTTP 403 | HTTP 403 - Nemate ovlasti za ovu radnju. | DA |
| Stvaranje vijesti (nacrt) | HTTP 201 | HTTP 201 | DA |
| Javni dohvat neobjavljene vijesti | HTTP 404 | HTTP 404 - Vijest nije pronađena | DA |
| Uređivanje vijesti | HTTP 204 | HTTP 204 | DA |
| Objavljivanje vijesti | HTTP 204 | HTTP 204 | DA |
| Javni dohvat objavljene vijesti, HTML sanitiziran | HTTP 200, bez `<script>` | HTTP 200, bodyHtml: `<p>Tekst <strong>vijesti</strong></p>` | DA |
| Povlačenje vijesti iz javnog prikaza | HTTP 204 | HTTP 204 | DA |
| Javni dohvat povučene vijesti | HTTP 404 | HTTP 404 - Vijest nije pronađena | DA |
| Urednik mijenja tuđu vijest | HTTP 404 | HTTP 404 - Vijest nije pronađena (tuđi zapis se ne otkriva) | DA |
| Urednik pokušava objaviti vijest | HTTP 403 | HTTP 403 - Nemate ovlasti za ovu radnju. | DA |
| Brisanje vijesti | HTTP 204 | HTTP 204 | DA |
| Pretraživanje bez pronađenih rezultata | HTTP 200, 0 vijesti | HTTP 200, 0 vijesti | DA |
| Dohvat nepostojećeg zapisa | HTTP 404 | HTTP 404 - Vijest nije pronađena | DA |
| Brisanje kategorije koja sadrži vijesti | HTTP 409 | HTTP 409 - Kategorija se koristi u vijestima | DA |
| API zahtjev s nevaljanim podacima (rezervacija bez polja) | HTTP 400 | HTTP 400 - Neispravan zahtjev | DA |
| Paginacija izvan dopuštenog raspona | HTTP 400 | HTTP 400 - Neispravan zahtjev | DA |
| Prijenos nedopuštene datoteke (PHP kod s nastavkom .png) | HTTP 415 | HTTP 415 - Odaberite valjanu JPEG ili PNG sliku | DA |
| Deaktivacija računa (administrator) | HTTP 200 | HTTP 200 | DA |
| Već otvorena sesija deaktiviranog korisnika | HTTP 401 | HTTP 401 - Prijavite se za nastavak. | DA |
| Prijava deaktiviranog korisnika | HTTP 403 | HTTP 403 - Račun je deaktiviran. Obratite se administratoru. | DA |
| Odjava urednika | HTTP 204 | HTTP 204 | DA |
| Zahtjev nakon odjave | HTTP 401 | HTTP 401 - Prijavite se za nastavak. | DA |

## Google Calendar sa stvarnim kalendarom

13. 12. 2026. s OAuth vjerodajnicama testnog kalendara:

| Korak | Očekivano | Dobiveno |
| --- | --- | --- |
| Nova rezervacija | Događaj „Rezervacija #…” u kalendaru, poveznica u administraciji | Događaj kreiran za otprilike 1 s; spremljeni `calendar_synced_at` i `htmlLink` |
| Otkazivanje preko API-ja (HTTP Basic) | Događaj obrisan | Red prazan, poveznica uklonjena, novo vrijeme zadnje sinkronizacije |
| `.\salon.cmd provjeri` (rezervacija, promjena, otkazivanje) | Kalendar prati promjene | Sve provjere prolaze, red za sinkronizaciju ostaje prazan |

Kvar servisa može se pokazati uživo. Postavi neispravan refresh token naredbom `.\salon.cmd kalendar` ili isključi mrežu, pa napravi rezervaciju. Rezervacija i dalje uspijeva, a kartica **Google Calendar** prikazuje broj ponovnih pokušaja, zadnju pogrešku (npr. `HTTP 400`) i vrijeme zadnje uspješne sinkronizacije.
