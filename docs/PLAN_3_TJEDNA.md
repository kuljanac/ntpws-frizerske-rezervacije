# Plan rada – sljedeća tri tjedna (predloženo, nisu profesorovi službeni rokovi)

Kolegij: Napredne tehnike projektiranja web servisa (2026./2027.)
Tema: Unos rezervacija za frizerske usluge kroz javnu stranicu

## Tjedan 1: 4.–10. 11. 2026.
**Marino**
- [x] Početni Flyway model (zaposlenici, usluge, radni sati, rezervacije)
- [x] Javni REST API: popis usluga, djelatnika, slobodnih termina i upis rezervacije
- [x] Backend provjera vremena, aktivnosti i pripadnosti usluge djelatniku
- [x] DB exclusion constraint i zaključavanje djelatnika u transakciji
- [x] Osnovni Maven/MVC testovi na GitHub Actions

**Tomislav (odvojena odgovornost)**
- [ ] Provjeriti React prikaz usluga i djelatnika
- [ ] Dogovoriti ugovor za prikaz slobodnih slotova i POST rezervaciju

## Tjedan 2: 11.–17. 11. 2026.
**Marino – implementacija dostupna za pregled u PR #2**
- [x] Flyway V2: app_users s rolama CUSTOMER, EMPLOYEE, EDITOR i ADMIN
- [x] Javna registracija i pregled vlastitog korisničkog računa
- [x] Spring Security, BCrypt i autorizacija administracije
- [x] Admin API za usluge, djelatnike, radno vrijeme i dodjele usluga
- [x] Admin pregled te otkazivanje aktivnih rezervacija
- [x] PR #2 spojen u main 4. 11. 2026., CI uspješan

**Tomislav (odvojena odgovornost)**
- [ ] React javno sučelje za termin i prijavu
- [ ] Dogovoriti integraciju s API-jem i prikaz grešaka 400/409

## Tjedan 3: 18.–24. 11. 2026.
**Marino**
- [x] PostgreSQL integracijski test: dva istodobna pokušaja rezervacije
- [x] Integracijska provjera tko smije pristupiti admin API-ju
- [x] CI pokretanje stvarne PostgreSQL baze bez Docker konfiguracije
- [x] Dokument API-ja i upute za ručno pokretanje
- [ ] Ručno pokrenuti projekt i demo tok na vlastitom računalu
- [ ] Dokumentirati rezultate demonstracije i pripremiti screenshotove
- [ ] S Tomislavom potvrditi granice API-ja, pogotovo statusne kodove i vremenske zone

## Iza ovog paketa (trebat će prije predaje)
- [ ] Jasno utvrditi obavezne zahtjeve i termine iz profesorovih smjernica
- [ ] Odlučiti o prijavi za React (HTTP Basic je zasad demonstracijski API način)
- [ ] Rate limiting, anti-spam, zaštita osobnih podataka i e-mail potvrde za javnu objavu
- [ ] Povezati React frontend, CMS i Google Calendar API (Tomislav)
- [x] Nacrti OpenAPI specifikacije, JSON Schema i ER dijagrama
- [ ] Pregled specifikacije, dodatni testni scenariji i demonstracija
- [ ] Po potrebi pregled prava CUSTOMER/EMPLOYEE/EDITOR – roles postoje, ali funkcionalnosti još nisu implementirane za sve
- [x] Backend odsutnosti/godišnjih odmora (PR #3)\n- [ ] Samostalna promjena termina (Tomislav)
- [ ] Provjeriti da su svi profesorovi obavezni elementi projekta demonstrabilni

**Napomena:** Checkliste označavaju implementaciju na radnoj grani, a ne nužno završeno spajanje u main.
