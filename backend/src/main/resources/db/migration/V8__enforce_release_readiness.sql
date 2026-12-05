
-- =====================================================
-- V8: Database-enforced release readiness
-- =====================================================

-- -----------------------------------------------------
-- 1. Validate release readiness before finalization
-- -----------------------------------------------------

CREATE OR REPLACE FUNCTION
public.guard_release_readiness_on_finalize()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    unready_count BIGINT;
BEGIN
    IF NEW.status = 'RELEASED'
       AND OLD.status IS DISTINCT FROM 'RELEASED'
    THEN

        SELECT COUNT(*)
        INTO unready_count
        FROM public.release_defects rd
        JOIN public.defects d
          ON d.id = rd.defect_id
        WHERE rd.release_id = NEW.id
          AND (
              d.status IS NULL
              OR d.status NOT IN (
                  'VERIFIED',
                  'CLOSED',
                  'REJECTED'
              )
          );

        IF unready_count > 0 THEN
            RAISE EXCEPTION
                'Release % has % unready linked defect(s)',
                NEW.id,
                unready_count
                USING
                    ERRCODE = '23514',
                    CONSTRAINT =
                        'ck_release_readiness_on_finalize';
        END IF;
    END IF;

    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_project_releases_readiness
BEFORE UPDATE OF status
ON public.project_releases
FOR EACH ROW
WHEN (
    NEW.status = 'RELEASED'
    AND OLD.status IS DISTINCT FROM 'RELEASED'
)
EXECUTE FUNCTION
public.guard_release_readiness_on_finalize();

-- -----------------------------------------------------
-- 2. Coordinate linked-defect status modifications
-- -----------------------------------------------------
--
-- Lock each linked parent release before accepting
-- a defect status or project change.
--
-- This coordinates with:
-- - finalization's UPDATE of project_releases
-- - V7's release-defect association row lock
--
-- A released version must retain ready dispositions.
-- -----------------------------------------------------

CREATE OR REPLACE FUNCTION
public.guard_linked_defect_changes()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    linked_release RECORD;
BEGIN
    IF NEW.status IS NOT DISTINCT FROM OLD.status
       AND NEW.project_id IS NOT DISTINCT FROM OLD.project_id
    THEN
        RETURN NEW;
    END IF;

    FOR linked_release IN

        SELECT
            pr.id,
            pr.status
        FROM public.project_releases pr
        JOIN public.release_defects rd
          ON rd.release_id = pr.id
        WHERE rd.defect_id = OLD.id
        ORDER BY pr.id
        FOR UPDATE OF pr

    LOOP

        -- A linked defect cannot move to another
        -- project, even while its release is DRAFT.

        IF NEW.project_id
           IS DISTINCT FROM OLD.project_id
        THEN
            RAISE EXCEPTION
                'Cannot move defect % because it is linked to release %',
                OLD.id,
                linked_release.id
                USING
                    ERRCODE = '23514',
                    CONSTRAINT =
                        'ck_linked_defect_project_immutable';
        END IF;

        -- Preserve release readiness after a
        -- version has already been finalized.

        IF linked_release.status = 'RELEASED'
           AND (
               NEW.status IS NULL
               OR NEW.status NOT IN (
                   'VERIFIED',
                   'CLOSED',
                   'REJECTED'
               )
           )
        THEN
            RAISE EXCEPTION
                'Defect % cannot become unready because release % is finalized',
                OLD.id,
                linked_release.id
                USING
                    ERRCODE = '23514',
                    CONSTRAINT =
                        'ck_released_defect_ready_status';
        END IF;

    END LOOP;

    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_defects_release_readiness
BEFORE UPDATE OF status, project_id
ON public.defects
FOR EACH ROW
EXECUTE FUNCTION
public.guard_linked_defect_changes();
