# Demonstracija i provjera zahtjeva

Pokreni aplikaciju prema [README-u](../README.md) na zasebnoj razvojnoj bazi. Učitaj [demo podatke](demo_seed.sql) nakon Flyway migracija. U demonstraciji koristi izmišljene podatke za korisnike i klijente.

| Stavka projektnog plana | Demonstracija | Automatizirana provjera |
| --- | --- | --- |
| Javni katalog, raspoloživi termini i upis rezervacije | Odaberi uslugu, frizera, datum i slobodan termin; potvrdi rezervaciju | Preglednik + Spring Boot + PostgreSQL; konflikt HTTP 409 i osvježavanje termina |
| Sprječavanje dvostruke rezervacije | Dva klijenta pokušaju zauzeti isti termin; uspije samo jedan | PostgreSQL integracijski testovi za istodobne rezervacije te promjenu nasuprot novoj rezervaciji |
| Prijava, registracija i uloge | Gost registrira CUSTOMER račun. ADMIN ulazi u administraciju, EDITOR u CMS | Preglednik testira registraciju, pogrešnu i ispravnu prijavu. Backend testira autorizaciju svih četiriju uloga |
| O projektu i profil | Otvori stranicu o projektu, prijavi se i spremi prikazno ime | Preglednik potvrđuje spremanje. API odbija anonimnu izmjenu i prazno ime |
| Usluge, frizeri, radni sati, dodjele i odsutnosti | Uredi katalog i raspored. Dodaj odsutnost pa provjeri da blokira termine | Preglednik i backend integracijski testovi |
| Administracija rezervacija | Pronađi rezervaciju i otkaži je | Preglednik i backend integracijski testovi |
| CMS | Dodaj kategoriju i nacrt, oblikuj tekst i prenesi sliku. Objavi vijest, pronađi je javnim filtrom, zamijeni sliku ili vrati vijest u nacrt | Formatiranje, autor i slika prikazuju se kod objave. API odbija tuđe nacrte, slike nacrta za javnost te nedopuštene i prevelike datoteke |
| Promjena i otkazivanje putem tokena | Spremi privatnu poveznicu, promijeni termin i zatim ga otkaži | Preglednik na mobilnom prikazu i backend. Pokriveni su valjan, neispravan i istekao token, konflikt i ponovna uporaba nakon otkaza |
| Vanjski servis | Ponovi kreiranje, promjenu i otkazivanje uz otvoreni demo Google Calendar | Kod simuliranog HTTP 503 i odgovora bez očekivanog ID-a zapis ostaje u redu. Valjan odgovor završava sinkronizaciju |
| Dokumentacija REST-a i modela | Otvori OpenAPI, JSON Schema i ER dijagram | `npm run check:api` validira OpenAPI i provjerava valjani i nevaljani primjer rezervacije |

Prije obrane treba provjeriti sljedeće:

- Kriteriji dopuštaju JSON ili XML za vlastiti REST API. Aplikacija koristi JSON. [Profesorove upute](https://gist.github.com/asimec1/82b53312bd1a2d340d90acde30f67320)
- Za Google Calendar postaviti OAuth i demonstrirati sinkronizaciju sa stvarnim testnim kalendarom. [Postavljanje Google Calendara](GOOGLE_CALENDAR.md)
- Dovršiti administraciju računa, promjenu lozinke i zahtjeve za autentifikaciju i odjavu. Za obranu pripremiti pregled svih obaveznih testova, snimke zaslona, prezentaciju i zaseban seminarski rad za svakog studenta.

Privatna poveznica prikazuje se pri izradi rezervacije i može se kopirati. Slanje e-mailom, zaštita javnih obrazaca od botova i produkcijska autentifikacija izvan su opsega lokalne demonstracije.
