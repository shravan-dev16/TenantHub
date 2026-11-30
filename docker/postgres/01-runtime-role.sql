\getenv runtime_password TENANTHUB_DB_PASSWORD
\getenv migration_password TENANTHUB_MIGRATION_PASSWORD
SELECT format('CREATE ROLE tenanthub_app LOGIN PASSWORD %L NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS', :'runtime_password') \gexec
SELECT format('CREATE ROLE tenanthub_migrator LOGIN PASSWORD %L NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS', :'migration_password') \gexec
GRANT CONNECT ON DATABASE tenanthub TO tenanthub_app;
GRANT CONNECT, CREATE ON DATABASE tenanthub TO tenanthub_migrator;
GRANT USAGE ON SCHEMA public TO tenanthub_app;
ALTER SCHEMA public OWNER TO tenanthub_migrator;
CREATE SCHEMA app AUTHORIZATION tenanthub_migrator;
GRANT USAGE ON SCHEMA app TO tenanthub_app;
ALTER DEFAULT PRIVILEGES FOR ROLE tenanthub_migrator IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO tenanthub_app;
ALTER DEFAULT PRIVILEGES FOR ROLE tenanthub_migrator IN SCHEMA public GRANT USAGE ON TYPES TO tenanthub_app;
