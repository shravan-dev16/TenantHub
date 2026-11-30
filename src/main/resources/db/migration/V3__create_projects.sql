CREATE TABLE projects (
    id uuid PRIMARY KEY,
    organization_id uuid NOT NULL REFERENCES organizations(id),
    name varchar(120) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_projects_organization_id ON projects (organization_id);
ALTER TABLE projects ENABLE ROW LEVEL SECURITY;
ALTER TABLE projects FORCE ROW LEVEL SECURITY;
CREATE POLICY projects_tenant_policy ON projects
USING (
    organization_id = app.current_organization_id()
    AND EXISTS (SELECT 1 FROM memberships m WHERE m.organization_id = projects.organization_id
                AND m.user_id = app.current_user_id() AND m.active)
)
WITH CHECK (
    organization_id = app.current_organization_id()
    AND EXISTS (SELECT 1 FROM memberships m WHERE m.organization_id = projects.organization_id
                AND m.user_id = app.current_user_id() AND m.active)
);
