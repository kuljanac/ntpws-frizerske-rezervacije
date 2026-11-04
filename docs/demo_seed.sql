-- Primjer isključivo za praznu razvojnu bazu. Pokrenuti ručno nakon Flyway V1.
INSERT INTO employees (id, display_name, active)
VALUES (1001, 'Ana Frizer', TRUE), (1002, 'Marko Barber', TRUE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO services (id, name, description, duration_minutes, price_eur, active)
VALUES (1001, 'Musko sisanje', 'Klasicno musko sisanje', 30, 15.00, TRUE),
       (1002, 'Zensko sisanje', 'Sisanje i oblikovanje', 60, 25.00, TRUE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO employee_services (employee_id, service_id)
VALUES (1001, 1001), (1001, 1002), (1002, 1001)
ON CONFLICT DO NOTHING;

INSERT INTO working_hours (employee_id, iso_day, start_time, end_time)
SELECT e.id, d.iso_day, TIME '09:00', TIME '17:00'
FROM (VALUES (1001), (1002)) e(id)
CROSS JOIN (VALUES (1), (2), (3), (4), (5)) d(iso_day)
ON CONFLICT (employee_id, iso_day) DO NOTHING;
