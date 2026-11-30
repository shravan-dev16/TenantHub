ALTER TABLE projects ADD CONSTRAINT uk_projects_id_organization UNIQUE (id, organization_id);

CREATE TABLE tasks (
    id uuid PRIMARY KEY,
    organization_id uuid NOT NULL,
    project_id uuid NOT NULL,
    title varchar(200) NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'TODO' CHECK (status IN ('TODO', 'IN_PROGRESS', 'DONE')),
    created_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY (project_id, organization_id) REFERENCES projects (id, organization_id)
);
CREATE INDEX idx_tasks_organization_project ON tasks (organization_id, project_id);
ALTER TABLE tasks ENABLE ROW LEVEL SECURITY;
ALTER TABLE tasks FORCE ROW LEVEL SECURITY;
CREATE POLICY tasks_tenant_policy ON tasks
USING (
    organization_id = app.current_organization_id()
    AND EXISTS (SELECT 1 FROM memberships m WHERE m.organization_id = tasks.organization_id
                AND m.user_id = app.current_user_id() AND m.active)
)
WITH CHECK (
    organization_id = app.current_organization_id()
    AND EXISTS (SELECT 1 FROM memberships m WHERE m.organization_id = tasks.organization_id
                AND m.user_id = app.current_user_id() AND m.active)
);
