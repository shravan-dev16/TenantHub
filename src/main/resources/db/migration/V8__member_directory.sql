-- This private index avoids recursive RLS queries on memberships.
CREATE TABLE app.membership_authorization (
    membership_id uuid PRIMARY KEY,
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    role public.membership_role NOT NULL,
    active boolean NOT NULL
);
REVOKE ALL ON app.membership_authorization FROM PUBLIC, tenanthub_app;

-- Migrations run as the table owner; restore FORCE before this transaction commits.
ALTER TABLE public.memberships NO FORCE ROW LEVEL SECURITY;
INSERT INTO app.membership_authorization (membership_id, organization_id, user_id, role, active)
SELECT id, organization_id, user_id, role, active FROM public.memberships;
ALTER TABLE public.memberships FORCE ROW LEVEL SECURITY;

CREATE FUNCTION app.sync_membership_authorization() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, app AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        DELETE FROM app.membership_authorization WHERE membership_id = OLD.id;
        RETURN OLD;
    END IF;
    INSERT INTO app.membership_authorization (membership_id, organization_id, user_id, role, active)
    VALUES (NEW.id, NEW.organization_id, NEW.user_id, NEW.role, NEW.active)
    ON CONFLICT (membership_id) DO UPDATE SET organization_id = EXCLUDED.organization_id,
        user_id = EXCLUDED.user_id, role = EXCLUDED.role, active = EXCLUDED.active;
    RETURN NEW;
END $$;
REVOKE ALL ON FUNCTION app.sync_membership_authorization() FROM PUBLIC;
CREATE TRIGGER sync_membership_authorization
AFTER INSERT OR UPDATE OR DELETE ON public.memberships
FOR EACH ROW EXECUTE FUNCTION app.sync_membership_authorization();

CREATE FUNCTION app.current_user_has_role(required_roles text[]) RETURNS boolean
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, app AS $$
    SELECT EXISTS (
        SELECT 1 FROM app.membership_authorization a
        WHERE a.organization_id = app.current_organization_id()
          AND a.user_id = app.current_user_id() AND a.active
          AND a.role::text = ANY(required_roles)
    )
$$;
REVOKE ALL ON FUNCTION app.current_user_has_role(text[]) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION app.current_user_has_role(text[]) TO tenanthub_app;

CREATE POLICY memberships_admin_read ON public.memberships FOR SELECT USING (
    organization_id = app.current_organization_id()
    AND app.current_user_has_role(ARRAY['OWNER', 'ADMIN'])
);
CREATE POLICY memberships_owner_deactivate ON public.memberships FOR UPDATE USING (
    organization_id = app.current_organization_id()
    AND role <> 'OWNER'
    AND app.current_user_has_role(ARRAY['OWNER'])
) WITH CHECK (
    organization_id = app.current_organization_id()
    AND role <> 'OWNER' AND NOT active
    AND app.current_user_has_role(ARRAY['OWNER'])
);
REVOKE UPDATE ON public.memberships FROM tenanthub_app;
GRANT UPDATE (active, updated_at) ON public.memberships TO tenanthub_app;
