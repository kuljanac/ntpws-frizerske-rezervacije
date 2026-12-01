# Google Calendar za lokalnu demonstraciju

Spring Boot šalje potvrđene rezervacije u jedan kalendar salona. Upis rezervacije stavlja promjenu u PostgreSQL red unutar iste transakcije. Radnik kreira događaj, ažurira isti događaj pri promjeni termina i briše ga pri otkazivanju. Šalje broj rezervacije i vrijeme, bez imena, e-maila, telefona ili poveznice klijenta. Izvor dostupnosti ostaje PostgreSQL.

## OAuth vjerodajnice

1. U Google Calendaru otvori zaseban kalendar za demo, pod računom koji će odobriti pristup. U njegovim postavkama pod **Integrate calendar** kopiraj **Calendar ID**.
2. U [Google Cloud Console](https://console.cloud.google.com/) odaberi projekt i omogući **Google Calendar API**. U **Google Auth Platform** postavi Branding, Audience i Data Access. Za vanjsku aplikaciju u statusu **Testing** dodaj Google račun vlasnika kalendara kao testnog korisnika.
3. U **Clients** kreiraj OAuth klijent vrste **Web application**. Kao **Authorized redirect URI** upiši točno `https://developers.google.com/oauthplayground`. Ovaj URI služi samo za jednokratno izdavanje refresh tokena.
4. U [Google OAuth 2.0 Playgroundu](https://developers.google.com/oauthplayground/) otvori postavke. Uključi **Use your own OAuth credentials**, unesi ID i secret tog klijenta, odaberi **Offline** i **Consent Screen**. U prvom koraku autoriziraj scope `https://www.googleapis.com/auth/calendar.events.owned` računom koji posjeduje demo kalendar. U drugom koraku klikni **Exchange authorization code for tokens** i spremi **refresh token**.
5. Postavi sljedeće varijable u okruženju procesa Spring Boot pa ponovno pokreni backend. Vjerodajnice pohrani u lokalno okruženje ili spremište tajni. Datoteka `.env.example` je predložak. Spring Boot sam ne učitava `.env`.

Na Windowsu možeš postaviti varijable u istom PowerShellu iz kojeg pokrećeš
`.\salon.cmd pokreni`. Ako aplikacija već radi, prvo je zaustavi naredbom
`.\salon.cmd zaustavi` kako bi novi backend preuzeo postavke.

| Varijabla | Vrijednost |
| --- | --- |
| `GOOGLE_CALENDAR_ENABLED` | `true` za uključivanje integracije |
| `GOOGLE_CALENDAR_ID` | ID zasebnog demo kalendara |
| `GOOGLE_CALENDAR_CLIENT_ID` | ID OAuth klijenta |
| `GOOGLE_CALENDAR_CLIENT_SECRET` | Secret istog OAuth klijenta |
| `GOOGLE_CALENDAR_REFRESH_TOKEN` | Refresh token dobiven u 4. koraku |

Refresh token za vanjsku aplikaciju u načinu **Testing** s ovim scopeom istječe nakon sedam dana. Za demonstraciju ga izdaj neposredno prije termina i provjeri pristup. [Googleova pravila za istek OAuth tokena](https://developers.google.com/identity/protocols/oauth2#expiration)

## Provjera za demonstraciju

1. Kao gost rezerviraj slobodan termin. U administratorskom prikazu **Google Calendar** osvježi stanje i otvori demo kalendar. Trebao bi se pojaviti događaj „Rezervacija #…” s vremenom salona.
2. Otvori privatnu poveznicu s potvrde rezervacije i promijeni vrijeme. Isti događaj treba dobiti novo vrijeme.
3. Otkaži rezervaciju kao gost ili administrator. Događaj treba nestati iz Google Calendara.
4. Ako prikaz pokazuje ponovne pokušaje, provjeri pristup kalendaru i OAuth postavke. Backend ponavlja neuspjele pozive uz rastući razmak do pet minuta. Red se puni i kada je integracija isključena. Uključivanje obrađuje promjene nastale nakon migracije V6.

Automatizirani testovi koriste PostgreSQL i simulirane odgovore Googlea za osvježavanje tokena, HTTP 503, uspješan HTTP odgovor bez očekivanog identifikatora događaja, ponovni pokušaj, kreiranje, promjenu i brisanje događaja. Obje neuspješne sinkronizacije ostavljaju zapis u redu. Živa provjera traži OAuth vjerodajnice vlasnika zasebnog testnog kalendara.

[Google OAuth za web poslužitelje](https://developers.google.com/identity/protocols/oauth2/web-server) · [Calendar API scopeovi](https://developers.google.com/workspace/calendar/api/auth)
