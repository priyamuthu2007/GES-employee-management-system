DO $employeehub_runtime_grants$
DECLARE
    app_table record;
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'employeehub_app') THEN
        RETURN;
    END IF;

    FOR app_table IN
        SELECT tablename
        FROM pg_tables
        WHERE schemaname = 'public'
          AND tablename IN (
              'app_users', 'employees', 'qualifications', 'employee_documents',
              'employee_activity', 'employment_history', 'departments', 'replaced_document_files'
          )
    LOOP
        IF app_table.tablename = 'app_users' THEN
            EXECUTE 'GRANT SELECT, INSERT ON TABLE public.app_users TO employeehub_app';
            EXECUTE 'GRANT UPDATE (token_version, enabled) ON TABLE public.app_users TO employeehub_app';
        ELSIF app_table.tablename = 'employee_activity' THEN
            EXECUTE 'GRANT SELECT, INSERT ON TABLE public.employee_activity TO employeehub_app';
        ELSE
            EXECUTE format(
                'GRANT SELECT, INSERT, UPDATE ON TABLE public.%I TO employeehub_app',
                app_table.tablename
            );
        END IF;
    END LOOP;

    FOR app_table IN
        SELECT sequence_namespace.nspname AS schema_name, sequence_relation.relname AS sequence_name
        FROM pg_class AS sequence_relation
        JOIN pg_namespace AS sequence_namespace ON sequence_namespace.oid = sequence_relation.relnamespace
        JOIN pg_depend AS dependency ON dependency.objid = sequence_relation.oid
        JOIN pg_class AS table_relation ON table_relation.oid = dependency.refobjid
        JOIN pg_namespace AS table_namespace ON table_namespace.oid = table_relation.relnamespace
        WHERE sequence_relation.relkind = 'S'
          AND dependency.deptype IN ('a', 'i')
          AND sequence_namespace.nspname = 'public'
          AND table_namespace.nspname = 'public'
          AND table_relation.relname IN (
              'app_users', 'employees', 'qualifications', 'employee_documents',
              'employee_activity', 'employment_history', 'departments', 'replaced_document_files'
          )
    LOOP
        EXECUTE format(
            'GRANT USAGE, SELECT ON SEQUENCE %I.%I TO employeehub_app',
            app_table.schema_name, app_table.sequence_name
        );
    END LOOP;

    EXECUTE 'REVOKE ALL ON TABLE public.flyway_schema_history FROM PUBLIC, employeehub_app';
END;
$employeehub_runtime_grants$;
