# Rezervacije frizerskih usluga

Projekt iz kolegija **Napredne tehnike projektiranja web servisa** (TVZ, 2026./2027.).

Članovi tima: **Marino Kuljanac** i **Tomislav Vrhoski**.

## Cilj

Web aplikacija koja omogućuje pregled frizerskih usluga i dostupnih termina te rezervaciju odabranog djelatnika. Projekt se razvija kao samostalna studentska aplikacija.

## Tehnologije

- Backend: Java 17, Spring Boot, Spring JDBC, Spring Security, Bean Validation
- Obrada sadržaja: jsoup za sanitizaciju obogaćenog teksta, Java ImageIO za ponovno kodiranje slika
- Baza podataka: PostgreSQL, Flyway
- Frontend: React + Vite
- Vanjska integracija: Google Calendar API uz OAuth 2.0

## Lokalni razvoj

Na pripremljenom Windows računalu iz korijena projekta pokreni:

```powershell
.\salon.cmd pokreni
```

Stranica je na `http://localhost:5173`. `.\salon.cmd prijava` kopira administratorsku lozinku, `.\salon.cmd provjeri` testira rezervacije na stvarnoj bazi, a `.\salon.cmd zaustavi` zaustavlja lokalne poslužitelje. [Postavljanje baze i sve naredbe](docs/DATABASE.md)

Za zasebno ručno postavljanje razvojnog okruženja:

1. Pokreni PostgreSQL 15+ lokalno. Kreiraj bazu `salon` i korisnika prema [uputama](docs/BACKEND_SETUP.md). Docker nije potreban.
2. Postavi `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` i po želji `SALON_ADMIN_EMAIL` i `SALON_ADMIN_PASSWORD` kao varijable procesa. Uz Java 17 i Maven 3.9+ pokreni `mvn spring-boot:run` iz mape `backend`.
3. Na praznoj razvojnoj bazi nakon migracija pokreni [demo seed](docs/demo_seed.sql) kroz pgAdmin ili `psql`.
4. Uz Node.js 24 i npm pokreni `npm ci`, zatim `npm run dev` iz mape `frontend`. Vite prosljeđuje `/api` na backend. Ako je na drugom portu, postavi `SALON_API_TARGET` prije pokretanja Vitea.

Backend: `http://localhost:8080` — Frontend: `http://localhost:5173`.

Prijava vrijedi do odjave ili ponovnog učitavanja stranice. Admin i urednik koriste isti obrazac za prijavu. Za demo urednički račun slijedi [upute za backend](docs/BACKEND_SETUP.md).

Za provjeru pokreni `mvn test` s lokalnom testnom bazom. Iz mape `frontend` pokreni `npm test`, `npm run check:api` i `npm run build`. Za Playwright pokreni `npx playwright install chromium`, pokreni backend na zasebnoj E2E bazi s testnim admin računom i pozovi `npm run test:e2e` s istim `SALON_ADMIN_*` varijablama. E2E testovi kreiraju vlastite zapise.

`npm run check:api` provjerava OpenAPI i demonstrira JSON Schemu rezervacije na valjanom i nevaljanom zahtjevu.

## Dokumentacija

- [Projektni plan i podjela zadataka](docs/PLAN.md)
- [Pregled API-ja](docs/API.md)
- [Upute za backend](docs/BACKEND_SETUP.md)
- [Lokalna PostgreSQL baza i pokretanje na Windowsu](docs/DATABASE.md)
- [Plan za sljedeća tri tjedna](docs/PLAN_3_TJEDNA.md)
- [OpenAPI specifikacija](docs/openapi.yaml)
- [ER dijagram](docs/ER_DIAGRAM.md)
- [Booking JSON Schema](docs/schemas/booking-request.schema.json)
- [Model podataka](docs/DATA_MODEL.md)
- [Demonstracija i status zahtjeva](docs/DEMO.md)
- [Postavljanje Google OAuth vjerodajnica](docs/GOOGLE_CALENDAR.md)

## Status

Javno sučelje, administracija, CMS i upravljanje rezervacijama rade kroz stvarni REST API. Google Calendar se uključuje nakon postavljanja lokalnih OAuth vjerodajnica. U [provjeri zahtjeva](docs/DEMO.md) evidentirane su stavke koje treba potvrditi prije obrane.

Ne dodavati `.env`, stvarne lozinke, tokene ili osobne podatke u Git.

Fotografija interijera za demonstraciju: [Unsplash](https://images.unsplash.com/photo-1560066984-138dadb4c035), [licenca](https://unsplash.com/license).
