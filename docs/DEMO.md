# Demonstracija i provjera zahtjeva

Pokreni aplikaciju prema [README-u](../README.md) na zasebnoj razvojnoj bazi. Učitaj [demo podatke](demo_seed.sql) nakon Flyway migracija. U demonstraciji koristi izmišljene podatke za korisnike i klijente.

| Stavka projektnog plana | Demonstracija | Automatizirana provjera |
| --- | --- | --- |
| Javni katalog, raspoloživi termini i upis rezervacije | Odaberi uslugu, frizera, datum i slobodan termin; potvrdi rezervaciju | Preglednik + Spring Boot + PostgreSQL; konflikt HTTP 409 i osvježavanje termina |
| Sprječavanje dvostruke rezervacije | Dva klijenta pokušaju zauzeti isti termin; uspije samo jedan | PostgreSQL integracijski testovi za istodobne rezervacije te promjenu nasuprot novoj rezervaciji |
| Prijava, registracija i uloge | Gost registrira CUSTOMER račun. ADMIN ulazi u administraciju, EDITOR u CMS | Preglednik testira registraciju, pogrešnu i ispravnu prijavu. Backend testira autorizaciju svih četiriju uloga |
| Usluge, frizeri, radni sati, dodjele i odsutnosti | Uredi katalog i raspored. Dodaj odsutnost pa provjeri da blokira termine | Preglednik i backend integracijski testovi |
| Administracija rezervacija | Pronađi rezervaciju i otkaži je | Preglednik i backend integracijski testovi |
| CMS | Dodaj kategoriju i nacrt. Objavi vijest, pronađi je javnim filtrom i vrati u nacrt | Preglednik i backend provjeravaju vidljivost, pretraživanje, ovlasti i rad s kategorijama |
| Promjena i otkazivanje putem tokena | Spremi privatnu poveznicu, promijeni termin i zatim ga otkaži | Preglednik na mobilnom prikazu i backend. Pokriveni su valjan, neispravan i istekao token, konflikt i ponovna uporaba nakon otkaza |
| Vanjski servis | Ponovi kreiranje, promjenu i otkazivanje uz otvoreni demo Google Calendar | PostgreSQL + simulirani Google HTTP. Živa provjera je na popisu prije demonstracije |
| Dokumentacija REST-a i modela | Otvori OpenAPI, JSON Schema i ER dijagram | Validacija OpenAPI specifikacije i testovi ruta |

Prije obrane treba provjeriti sljedeće:

- U repozitoriju je [timski plan](PLAN.md). Službeni kriteriji za projekt u 2026./2027. nisu priloženi. [Javni plan TVZ-a za 2025./2026.](https://moj.tvz.hr/service/popis_pred_ex.php?jezik=hrv&stu=ispecinf1) navodi PHP, XML i dinamički WSDL među ciljevima i ishodima kolegija. S profesorom treba potvrditi prihvaća li se predloženi Java/REST/OpenAPI projekt i traže li se XML/XSD ili WSDL kao dodatni artefakti.
- Projektni plan označava Google Calendar i samostalnu promjenu termina kao prijedloge za potvrdu. Za Google Calendar treba postaviti OAuth i demonstrirati sinkronizaciju sa stvarnim testnim kalendarom prema [uputama](GOOGLE_CALENDAR.md).
- Uloga EMPLOYEE trenutno ima običan korisnički pristup. Nema zaseban prikaz smjena i rezervacija. Provjeriti traži li ga projektni kriterij.

Privatna poveznica prikazuje se pri izradi rezervacije i može se kopirati. Slanje e-mailom, zaštita javnih obrazaca od botova i produkcijska autentifikacija izvan su opsega lokalne demonstracije.
