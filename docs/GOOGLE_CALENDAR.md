# Google Calendar za lokalnu demonstraciju

Spring Boot šalje potvrđene rezervacije u jedan kalendar salona. Upis rezervacije stavlja promjenu u PostgreSQL red unutar iste transakcije. Radnik kreira događaj, ažurira isti događaj pri promjeni termina i briše ga pri otkazivanju. Šalje broj rezervacije i vrijeme, bez imena, e-maila, telefona ili poveznice klijenta. Izvor dostupnosti ostaje PostgreSQL.

## OAuth vjerodajnice

1. U Google Calendaru otvori zaseban kalendar za demo, pod računom koji će odobriti pristup. U njegovim postavkama pod **Integrate calendar** kopiraj **Calendar ID**.
2. U [Google Cloud Console](https://console.cloud.google.com/) odaberi projekt i omogući **Google Calendar API**. U **Google Auth Platform** postavi Branding, Audience i Data Access. Za vanjsku aplikaciju u statusu **Testing** dodaj Google račun vlasnika kalendara kao testnog korisnika.
3. U **Clients** kreiraj OAuth klijent vrste **Web application**. Kao **Authorized redirect URI** upiši točno `https://developers.google.com/oauthplayground`. Ovaj URI služi samo za jednokratno izdavanje refresh tokena.
4. U [Google OAuth 2.0 Playgroundu](https://developers.google.com/oauthplayground/) otvori postavke. Uključi **Use your own OAuth credentials**, unesi ID i secret tog klijenta, odaberi **Offline** i **Consent Screen**. U prvom koraku autoriziraj scope `https://www.googleapis.com/auth/calendar.events.owned` računom koji posjeduje demo kalendar. U drugom koraku klikni **Exchange authorization code for tokens** i spremi **refresh token**.
5. Na pripremljenom Windows računalu pokreni `.\salon.cmd kalendar` i unesi ID kalendara, Client ID, Client secret i refresh token. Secret i token unose se skriveno i spremaju u `settings.clixml` izvan repozitorija, šifrirani Windows DPAPI-jem. Zatim pokreni `.\salon.cmd zaustavi` pa `.\salon.cmd pokreni`; skripta ih tada predaje backendu kao varijable procesa. Za isključivanje integracije pokreni `pwsh scripts/Set-GoogleCalendar.ps1 -Disable`.

Na drugom sustavu postavi iste varijable u okruženju procesa Spring Boot. Datoteka `.env.example` je predložak, a Spring Boot sam ne učitava `.env`. Tajne nikad ne idu u Git ni u frontend.

| Varijabla | Vrijednost |
| --- | --- |
| `GOOGLE_CALENDAR_ENABLED` | `true` za uključivanje integracije |
| `GOOGLE_CALENDAR_ID` | ID zasebnog demo kalendara |
| `GOOGLE_CALENDAR_CLIENT_ID` | ID OAuth klijenta |
| `GOOGLE_CALENDAR_CLIENT_SECRET` | Secret istog OAuth klijenta |
| `GOOGLE_CALENDAR_REFRESH_TOKEN` | Refresh token dobiven u 4. koraku |

## Što aplikacija radi s odgovorom

| Situacija | Ponašanje |
| --- | --- |
| Uspješan odgovor | Iz JSON-a se čitaju `id` (mora odgovarati poslanom ključu) i `htmlLink`. Uz rezervaciju se spremaju poveznica i `calendar_synced_at`, a zapis se uklanja iz reda. |
| Servis ne odgovara ili vraća pogrešku (npr. 503, istekao token) | Rezervacija ostaje valjana. Zapis ostaje u redu s `last_error` i ponovnim pokušajem nakon 5 s, 10 s, 20 s i tako dalje, najviše 5 minuta. |
| Odgovor bez očekivanog polja | Tretira se kao pogreška: zapis ostaje u redu i pokušava se ponovno. |
| Vremensko ograničenje | 3 s za spajanje, 4 s za čitanje odgovora. |
| Nepotrebni pozivi | Šalje se samo kada se promijeni početak, kraj ili status rezervacije (okidač baze). Pristupni token se pamti dok ne istekne. |

Administracija → **Google Calendar** prikazuje broj zapisa na čekanju, ponovne pokušaje, **vrijeme zadnje uspješne sinkronizacije** i zadnju pogrešku. Administracija → **Rezervacije** uz svaku rezervaciju prikazuje vrijeme sinkronizacije i poveznicu **Otvori događaj**.

Refresh token za vanjsku aplikaciju u načinu **Testing** s ovim scopeom istječe nakon sedam dana. Za demonstraciju ga izdaj neposredno prije termina i provjeri pristup. [Googleova pravila za istek OAuth tokena](https://developers.google.com/identity/protocols/oauth2#expiration)

## Provjera za demonstraciju

1. Kao gost rezerviraj slobodan termin. U administratorskom prikazu **Google Calendar** osvježi stanje i otvori demo kalendar. Trebao bi se pojaviti događaj „Rezervacija #…” s vremenom salona.
2. Otvori privatnu poveznicu s potvrde rezervacije i promijeni vrijeme. Isti događaj treba dobiti novo vrijeme.
3. Otkaži rezervaciju kao gost ili administrator. Događaj treba nestati iz Google Calendara.
4. Ako prikaz pokazuje ponovne pokušaje, provjeri pristup kalendaru i OAuth postavke. Backend ponavlja neuspjele pozive uz rastući razmak do pet minuta. Red se puni i kada je integracija isključena. Uključivanje obrađuje promjene nastale nakon migracije V6.

Automatizirani testovi koriste PostgreSQL i simulirane odgovore Googlea za osvježavanje tokena, HTTP 503, uspješan HTTP odgovor bez očekivanog identifikatora događaja, ponovni pokušaj, kreiranje, promjenu i brisanje događaja. Obje neuspješne sinkronizacije ostavljaju zapis u redu. Živa provjera traži OAuth vjerodajnice vlasnika zasebnog testnog kalendara.

[Google OAuth za web poslužitelje](https://developers.google.com/identity/protocols/oauth2/web-server) · [Calendar API scopeovi](https://developers.google.com/workspace/calendar/api/auth)
