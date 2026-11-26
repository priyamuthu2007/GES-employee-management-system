\getenv migration_password DATABASE_MIGRATION_PASSWORD
\getenv runtime_password DATABASE_RUNTIME_PASSWORD
SELECT current_database() AS database_name \gset

CREATE ROLE employeehub_migrator LOGIN PASSWORD :'migration_password';
CREATE ROLE employeehub_app LOGIN PASSWORD :'runtime_password';

GRANT CONNECT ON DATABASE :"database_name" TO employeehub_migrator, employeehub_app;
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
GRANT USAGE, CREATE ON SCHEMA public TO employeehub_migrator;
GRANT USAGE ON SCHEMA public TO employeehub_app;

ALTER TABLE public.app_users OWNER TO employeehub_migrator;
ALTER TABLE public.employees OWNER TO employeehub_migrator;
ALTER TABLE public.qualifications OWNER TO employeehub_migrator;
ALTER TABLE public.employee_documents OWNER TO employeehub_migrator;
ALTER TABLE public.employee_activity OWNER TO employeehub_migrator;
ALTER TABLE public.employment_history OWNER TO employeehub_migrator;
ALTER TABLE public.departments OWNER TO employeehub_migrator;
ALTER TABLE public.replaced_document_files OWNER TO employeehub_migrator;
ALTER TABLE public.flyway_schema_history OWNER TO employeehub_migrator;

DO $employeehub_sequence_owners$
DECLARE
    sequence_row record;
BEGIN
    FOR sequence_row IN
        SELECT sequence_namespace.nspname AS schema_name, sequence_relation.relname AS sequence_name
        FROM pg_class AS sequence_relation
        JOIN pg_namespace AS sequence_namespace ON sequence_namespace.oid = sequence_relation.relnamespace
        JOIN pg_depend AS dependency ON dependency.objid = sequence_relation.oid
        JOIN pg_class AS table_relation ON table_relation.oid = dependency.refobjid
        JOIN pg_namespace AS table_namespace ON table_namespace.oid = table_relation.relnamespace
        WHERE sequence_relation.relkind = 'S'
          AND dependency.deptype IN ('a', 'i')
          AND table_namespace.nspname = 'public'
          AND table_relation.relname IN (
              'app_users', 'employees', 'qualifications', 'employee_documents',
              'employee_activity', 'employment_history', 'departments', 'replaced_document_files'
          )
    LOOP
        EXECUTE format(
            'ALTER SEQUENCE %I.%I OWNER TO employeehub_migrator',
            sequence_row.schema_name, sequence_row.sequence_name
        );
    END LOOP;
END;
$employeehub_sequence_owners$;

GRANT SELECT, INSERT ON TABLE public.app_users TO employeehub_app;
GRANT UPDATE (token_version, enabled) ON TABLE public.app_users TO employeehub_app;
GRANT SELECT, INSERT, UPDATE ON TABLE public.employees, public.qualifications,
    public.employee_documents, public.employment_history, public.departments,
    public.replaced_document_files TO employeehub_app;
GRANT SELECT, INSERT ON TABLE public.employee_activity TO employeehub_app;
DO $employeehub_runtime_sequences$
DECLARE
    sequence_row record;
BEGIN
    FOR sequence_row IN
        SELECT sequence_namespace.nspname AS schema_name, sequence_relation.relname AS sequence_name
        FROM pg_class AS sequence_relation
        JOIN pg_namespace AS sequence_namespace ON sequence_namespace.oid = sequence_relation.relnamespace
        JOIN pg_depend AS dependency ON dependency.objid = sequence_relation.oid
        JOIN pg_class AS table_relation ON table_relation.oid = dependency.refobjid
        JOIN pg_namespace AS table_namespace ON table_namespace.oid = table_relation.relnamespace
        WHERE sequence_relation.relkind = 'S'
          AND dependency.deptype IN ('a', 'i')
          AND table_namespace.nspname = 'public'
          AND table_relation.relname IN (
              'app_users', 'employees', 'qualifications', 'employee_documents',
              'employee_activity', 'employment_history', 'departments', 'replaced_document_files'
          )
    LOOP
        EXECUTE format(
            'GRANT USAGE, SELECT ON SEQUENCE %I.%I TO employeehub_app',
            sequence_row.schema_name, sequence_row.sequence_name
        );
    END LOOP;
END;
$employeehub_runtime_sequences$;

REVOKE ALL ON TABLE public.flyway_schema_history FROM PUBLIC, employeehub_app;
