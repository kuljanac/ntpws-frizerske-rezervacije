# Model podataka (nacrt)

Predloženi entiteti: `app_user`, `user_role`, `employee`, `service`, `employee_service`, `working_hours`, `absence`, `booking`, `news`, `news_category`, `news_category_assignment`.

`booking`: identifikator, korisnik, djelatnik, usluga, početak, završetak, status, datum kreiranja. Potreban DB-level mehanizam protiv vremenskog preklapanja aktivnih rezervacija za istog djelatnika (npr. PostgreSQL exclusion constraint nad `tstzrange` i `employee_id`).

Izraditi ER dijagram i migracije prije implementacije API-ja. Rezervacija se ne smije oslanjati samo na frontend provjeru slobodnog termina.
