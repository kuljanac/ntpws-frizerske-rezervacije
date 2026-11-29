\getenv app_password SALON_DB_PASSWORD

SELECT format('CREATE ROLE salon LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION PASSWORD %L', :'app_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'salon')
\gexec

SELECT 'CREATE DATABASE salon OWNER salon'
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'salon')
\gexec

SELECT 'CREATE DATABASE salon_test OWNER salon'
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'salon_test')
\gexec
