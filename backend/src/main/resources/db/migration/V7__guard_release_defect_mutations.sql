
-- =========================================================
-- V7: Guard release-defect associations
--
-- Goals:
-- 1. Lock the parent release before link/unlink operations.
-- 2. Prevent changes to RELEASED or CANCELLED releases.
-- 3. Prevent cross-project associations.
-- 4. Keep association records immutable: unlink/relink
--    instead of modifying an existing association.
-- =========================================================

CREATE OR REPLACE FUNCTION public.guard_release_defect_mutations()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    target_release_id BIGINT;
    parent_project_id BIGINT;
    parent_status VARCHAR(20);
    defect_project_id BIGINT;
BEGIN
    -- Existing associations are immutable.
    -- Use DELETE followed by INSERT to change an association.

    IF TG_OP = 'UPDATE' THEN
        RAISE EXCEPTION
            'Release-defect associations cannot be updated'
            USING
                ERRCODE = '23514',
                CONSTRAINT = 'ck_release_defects_immutable';
    END IF;

    -- Identify the parent release.
    -- DELETE uses OLD; INSERT uses NEW.

    IF TG_OP = 'DELETE' THEN
        target_release_id := OLD.release_id;
    ELSE
        target_release_id := NEW.release_id;
    END IF;

    -- Lock the release row until the transaction ends.
    --
    -- This coordinates association mutations with a
    -- concurrent UPDATE of project_releases.

    SELECT
        pr.project_id,
        pr.status
    INTO
        parent_project_id,
        parent_status
    FROM public.project_releases pr
    WHERE pr.id = target_release_id
    FOR UPDATE OF pr;

    IF NOT FOUND THEN
        RAISE EXCEPTION
            'Parent release does not exist'
            USING ERRCODE = '23503';
    END IF;

    -- Terminal releases cannot be changed.

    IF parent_status IN ('RELEASED', 'CANCELLED') THEN
        RAISE EXCEPTION
            'Cannot modify defects of a terminal release'
            USING
                ERRCODE = '23514',
                CONSTRAINT = 'ck_release_defects_editable_release';
    END IF;

    -- For INSERT, also enforce same-project ownership.

    IF TG_OP = 'INSERT' THEN

        SELECT d.project_id
        INTO defect_project_id
        FROM public.defects d
        WHERE d.id = NEW.defect_id;

        IF NOT FOUND THEN
            RAISE EXCEPTION
                'Defect does not exist'
                USING ERRCODE = '23503';
        END IF;

        IF defect_project_id IS DISTINCT FROM parent_project_id THEN
            RAISE EXCEPTION
                'Defect and release must belong to the same project'
                USING
                    ERRCODE = '23514',
                    CONSTRAINT = 'ck_release_defects_same_project';
        END IF;

        RETURN NEW;
    END IF;

    RETURN OLD;
END;
$$;

CREATE TRIGGER trg_release_defects_guard_mutations
BEFORE INSERT OR UPDATE OR DELETE
ON public.release_defects
FOR EACH ROW
EXECUTE FUNCTION public.guard_release_defect_mutations();

