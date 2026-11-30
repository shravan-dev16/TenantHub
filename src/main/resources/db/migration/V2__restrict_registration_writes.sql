DROP POLICY organizations_insert_policy ON organizations;
CREATE POLICY organizations_insert_policy ON organizations FOR INSERT
WITH CHECK (
    id = app.current_organization_id()
    AND created_by_user_id = app.current_user_id()
);

-- The first owner can only be added to an organization created in this transaction.
CREATE POLICY organizations_bootstrap_select_policy ON organizations FOR SELECT
USING (
    id = app.current_organization_id()
    AND created_by_user_id = app.current_user_id()
    AND xmin = pg_current_xact_id()::text::xid
);

DROP POLICY memberships_insert_policy ON memberships;
CREATE POLICY memberships_insert_policy ON memberships FOR INSERT
WITH CHECK (
    user_id = app.current_user_id()
    AND organization_id = app.current_organization_id()
    AND role = 'OWNER'
    AND active
    AND EXISTS (
        SELECT 1 FROM organizations o
        WHERE o.id = memberships.organization_id
          AND o.created_by_user_id = app.current_user_id()
          AND o.xmin = pg_current_xact_id()::text::xid
    )
);
