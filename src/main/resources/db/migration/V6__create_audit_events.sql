CREATE TABLE audit_events (
    id uuid PRIMARY KEY,
    organization_id uuid NOT NULL REFERENCES organizations(id),
    actor_user_id uuid NOT NULL REFERENCES users(id),
    action varchar(80) NOT NULL,
    resource_id uuid NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_events_org_time ON audit_events (organization_id, created_at DESC);
ALTER TABLE audit_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE audit_events FORCE ROW LEVEL SECURITY;
CREATE POLICY audit_events_insert_policy ON audit_events FOR INSERT WITH CHECK (
    organization_id = app.current_organization_id()
    AND actor_user_id = app.current_user_id()
    AND EXISTS (SELECT 1 FROM memberships m WHERE m.organization_id = audit_events.organization_id
                AND m.user_id = app.current_user_id() AND m.active)
);
CREATE POLICY audit_events_select_policy ON audit_events FOR SELECT USING (
    organization_id = app.current_organization_id()
    AND EXISTS (SELECT 1 FROM memberships m WHERE m.organization_id = audit_events.organization_id
                AND m.user_id = app.current_user_id() AND m.active AND m.role IN ('OWNER', 'ADMIN'))
);
