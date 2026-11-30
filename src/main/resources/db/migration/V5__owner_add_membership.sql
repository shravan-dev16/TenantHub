CREATE POLICY memberships_owner_insert_policy ON memberships FOR INSERT
WITH CHECK (
    organization_id = app.current_organization_id()
    AND user_id <> app.current_user_id()
    AND role IN ('ADMIN', 'MEMBER')
    AND active
    AND EXISTS (
        SELECT 1 FROM memberships actor
        WHERE actor.user_id = app.current_user_id()
          AND actor.organization_id = app.current_organization_id()
          AND actor.active
          AND actor.role = 'OWNER'
    )
);
