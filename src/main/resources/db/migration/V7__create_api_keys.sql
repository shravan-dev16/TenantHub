CREATE TABLE api_keys (
    id uuid PRIMARY KEY,
    organization_id uuid NOT NULL REFERENCES organizations(id),
    name varchar(120) NOT NULL,
    key_hash varchar(64) NOT NULL UNIQUE,
    created_by_user_id uuid NOT NULL REFERENCES users(id),
    created_at timestamptz NOT NULL DEFAULT now(),
    revoked_at timestamptz
);
CREATE INDEX idx_api_keys_organization ON api_keys (organization_id);
ALTER TABLE api_keys ENABLE ROW LEVEL SECURITY;
ALTER TABLE api_keys FORCE ROW LEVEL SECURITY;
CREATE POLICY api_keys_admin_policy ON api_keys
USING (
    organization_id = app.current_organization_id()
    AND EXISTS (SELECT 1 FROM memberships m WHERE m.organization_id = api_keys.organization_id
                AND m.user_id = app.current_user_id() AND m.active AND m.role IN ('ADMIN', 'OWNER'))
)
WITH CHECK (
    organization_id = app.current_organization_id()
    AND EXISTS (SELECT 1 FROM memberships m WHERE m.organization_id = api_keys.organization_id
                AND m.user_id = app.current_user_id() AND m.active AND m.role IN ('ADMIN', 'OWNER'))
);
