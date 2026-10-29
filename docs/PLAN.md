# Plan projekta

## Funkcionalni opseg

- Javni pregled djelatnika i usluga
- Pregled slobodnih termina i rezervacija
- Administracija rasporeda, djelatnika i usluga
- Registracija/prijava i uloge: CUSTOMER, EMPLOYEE, EDITOR, ADMIN
- CMS: vijesti, kategorije, objava/nacrt, pretraživanje i filtriranje
- Vanjski servis: Google Calendar API (predloženo; čeka potvrdu)
- Dodatna funkcionalnost: sigurna samostalna promjena termina (predloženo; čeka potvrdu)

## Sigurnost rezervacija

Kod rezervacije potrebno je u transakciji zaključati djelatnika, provjeriti preklapanja te u bazi zaštititi intervale dodatnim ograničenjem. Testirati s dva istodobna zahtjeva za istog djelatnika.

## Zadatci

### Marino
- Arhitektura, model baze i migracije
- Backend za djelatnike, usluge i rezervacije
- Autentifikacija i autorizacija
- Zaštita od istodobnih rezervacija i integracijski test

### Tomislav
- React javno i administracijsko sučelje
- Backend za vijesti/kategorije i CMS
- Google Calendar API povezivanje
- Promjena termina preko sigurnog tokena i testovi

### Zajedno
- OpenAPI dokumentacija, validacija i obrada pogrešaka
- ER dijagram, JSON Schema, testni slučajevi i demonstracija

## Redoslijed

1. Potvrditi prijedloge s profesorom; dogovoriti podjelu i Git način rada.
2. Definirati model baze, REST ugovor i korisničke uloge.
3. Izgraditi minimalni tok rezervacije s kontrolom konkurentnosti.
4. Izgraditi UI, CMS i integraciju vanjskog servisa.
5. Dovršiti testove, dokumentaciju i demonstraciju.
