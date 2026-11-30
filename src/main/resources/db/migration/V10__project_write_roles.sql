DROP POLICY projects_tenant_policy ON projects;

CREATE POLICY projects_member_read ON projects FOR SELECT USING (
    organization_id = app.current_organization_id()
    AND EXISTS (SELECT 1 FROM memberships m WHERE m.organization_id = projects.organization_id
                AND m.user_id = app.current_user_id() AND m.active)
);

CREATE POLICY projects_admin_insert ON projects FOR INSERT WITH CHECK (
    organization_id = app.current_organization_id()
    AND EXISTS (SELECT 1 FROM memberships m WHERE m.organization_id = projects.organization_id
                AND m.user_id = app.current_user_id() AND m.active AND m.role IN ('OWNER', 'ADMIN'))
);

CREATE POLICY projects_admin_update ON projects FOR UPDATE USING (
    organization_id = app.current_organization_id()
    AND EXISTS (SELECT 1 FROM memberships m WHERE m.organization_id = projects.organization_id
                AND m.user_id = app.current_user_id() AND m.active AND m.role IN ('OWNER', 'ADMIN'))
) WITH CHECK (
    organization_id = app.current_organization_id()
    AND EXISTS (SELECT 1 FROM memberships m WHERE m.organization_id = projects.organization_id
                AND m.user_id = app.current_user_id() AND m.active AND m.role IN ('OWNER', 'ADMIN'))
);

CREATE POLICY projects_admin_delete ON projects FOR DELETE USING (
    organization_id = app.current_organization_id()
    AND EXISTS (SELECT 1 FROM memberships m WHERE m.organization_id = projects.organization_id
                AND m.user_id = app.current_user_id() AND m.active AND m.role IN ('OWNER', 'ADMIN'))
);
