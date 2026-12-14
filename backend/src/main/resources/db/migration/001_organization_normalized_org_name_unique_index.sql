-- PharmaGuard Migration 001: Database-level normalized uniqueness on public.organization(org_name)
--
-- Migration mechanism note:
--   This repository does not currently use Flyway or Liquibase; base application.yml and
--   application-prod.yml default spring.jpa.hibernate.ddl-auto to validate (while
--   application-local.yml defaults to update), and Hibernate cannot generate PostgreSQL
--   functional/expression unique indexes. Apply this script explicitly with psql
--   (ON_ERROR_STOP=1) after reviewing the pre-migration duplicate check below.
--
-- Pre-migration read-only duplicate check (run before applying):
--   SELECT LOWER(BTRIM(org_name)) AS normalized_org_name, COUNT(*) AS row_count,
--          ARRAY_AGG(id ORDER BY id) AS org_ids, ARRAY_AGG(org_name ORDER BY id) AS raw_names
--   FROM public.organization
--   GROUP BY LOWER(BTRIM(org_name))
--   HAVING COUNT(*) > 1;
--
-- Manual execution (outside a transaction if switching to CREATE UNIQUE INDEX CONCURRENTLY):
--   docker exec -i pharmaguard-db psql -U postgres -d pharmaguard -v ON_ERROR_STOP=1 < backend/src/main/resources/db/migration/001_organization_normalized_org_name_unique_index.sql

DO $$
DECLARE
    duplicate_count INTEGER;
BEGIN
    SELECT COUNT(*)
    INTO duplicate_count
    FROM (
        SELECT LOWER(BTRIM(org_name))
        FROM public.organization
        GROUP BY LOWER(BTRIM(org_name))
        HAVING COUNT(*) > 1
    ) duplicates;

    IF duplicate_count > 0 THEN
        RAISE EXCEPTION 'Cannot create uk_organization_org_name_normalized: found % duplicate normalized org_name group(s). Resolve duplicates manually before retrying.', duplicate_count;
    END IF;
END
$$;

-- For zero-downtime online creation on large tables, run directly outside DO/transaction blocks:
--   CREATE UNIQUE INDEX CONCURRENTLY IF NOT EXISTS uk_organization_org_name_normalized
--       ON public.organization (LOWER(BTRIM(org_name)));
CREATE UNIQUE INDEX IF NOT EXISTS uk_organization_org_name_normalized
    ON public.organization (LOWER(BTRIM(org_name)));
