DROP POLICY memberships_owner_deactivate ON public.memberships;
CREATE POLICY memberships_owner_manage ON public.memberships FOR UPDATE USING (
    organization_id = app.current_organization_id()
    AND role IN ('ADMIN', 'MEMBER')
    AND app.current_user_has_role(ARRAY['OWNER'])
) WITH CHECK (
    organization_id = app.current_organization_id()
    AND role IN ('ADMIN', 'MEMBER')
    AND app.current_user_has_role(ARRAY['OWNER'])
);
GRANT UPDATE (role) ON public.memberships TO tenanthub_app;
