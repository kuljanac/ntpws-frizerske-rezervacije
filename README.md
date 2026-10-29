# Rezervacije frizerskih usluga

Projekt iz kolegija **Napredne tehnike projektiranja web servisa** (TVZ, 2026./2027.).

Članovi tima: **Marino Kuljanac** i **Tomislav Vrhoski**.

## Cilj

Web aplikacija koja omogućuje pregled frizerskih usluga i dostupnih termina te rezervaciju odabranog djelatnika. Projekt se razvija kao samostalna studentska aplikacija.

## Tehnologije

- Backend: Java 17, Spring Boot, Spring Data JPA, Bean Validation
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
- [Model podataka](docs/DATA_MODEL.md)

## Status

Početna dokumentacija i struktura repozitorija; implementacija API-ja je u pripremi. Autentifikacija i autorizacija, CMS, Google Calendar i dodatna funkcionalnost tek trebaju implementaciju i testove prije predaje.

Ne dodavati `.env`, stvarne lozinke, tokene ili osobne podatke u Git.
