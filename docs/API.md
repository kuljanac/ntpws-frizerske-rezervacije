# Predloženi REST API (radni nacrt)

| Metoda | Ruta | Uloga |
| --- | --- | --- |
| GET | /api/services | Javno |
| GET | /api/employees | Javno |
| GET | /api/availability?employeeId=&date= | Javno |
| POST | /api/bookings | Korisnik / gost prema odluci tima |
| GET | /api/bookings/me | Registrirani korisnik |
| PATCH | /api/bookings/{id}/cancel | Vlasnik rezervacije / administrator |
| GET | /api/news | Javno |
| GET | /api/news/categories | Javno |
| POST | /api/admin/news | Urednik / administrator |
| PATCH | /api/admin/news/{id} | Urednik / administrator |

API još nije implementiran. Potrebno je opisati DTO-ove, validaciju, statusne kodove, prava pristupa, paginaciju te OpenAPI i JSON Schema.
