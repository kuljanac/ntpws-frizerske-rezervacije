# Rezervacije frizerskih usluga

Projekt iz kolegija **Napredne tehnike projektiranja web servisa** (TVZ, 2026./2027.).

Članovi tima: **Marino Kuljanac** i **Tomislav Vrhoski**.

## Cilj

Web aplikacija koja omogućuje pregled frizerskih usluga i dostupnih termina te rezervaciju odabranog djelatnika. Projekt se razvija kao samostalna studentska aplikacija.

## Tehnologije

- Backend: Java 17, Spring Boot, Spring JDBC, Spring Security, Bean Validation
- Baza podataka: PostgreSQL, Flyway
- Frontend: React + Vite
- Vanjska integracija (plan): Google Calendar API

## Lokalni razvoj

1. Instalirati i pokrenuti PostgreSQL lokalno (bez Dockera), zatim kreirati bazu `salon` i korisnika prema `.env.example`.
2. Backend: `cd backend && mvn spring-boot:run` (podesiti DB_URL, DB_USERNAME i DB_PASSWORD kroz environment varijable)
3. Frontend: `cd frontend && npm install && npm run dev`

Backend: `http://localhost:8080` — Frontend: `http://localhost:5173`.

## Dokumentacija

- [Projektni plan i podjela zadataka](docs/PLAN.md)
- [Pregled API-ja](docs/API.md)
- [Upute za backend](docs/BACKEND_SETUP.md)
- [Plan za sljedeća tri tjedna](docs/PLAN_3_TJEDNA.md)
- [OpenAPI specifikacija](docs/openapi.yaml)
- [ER dijagram](docs/ER_DIAGRAM.md)
- [Booking JSON Schema](docs/schemas/booking-request.schema.json)
- [Model podataka](docs/DATA_MODEL.md)

## Status

Javni API, registracija, Spring Security, administracija usluga i rasporeda,
PostgreSQL testovi te zabrana dvostrukih rezervacija spojeni su u `main`
(PR #1 i #2). Dodatna backend nadogradnja dodaje odsutnosti djelatnika,
administratorske GET prikaze i testove. Frontend, CMS, Google Calendar API,
samostalne promjene termina i dio zahtjeva iz smjernica još nisu završeni.

Ne dodavati `.env`, stvarne lozinke, tokene ili osobne podatke u Git.
