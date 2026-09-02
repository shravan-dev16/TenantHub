CREATE SCHEMA IF NOT EXISTS app;

CREATE OR REPLACE FUNCTION app.current_user_id()
RETURNS uuid
LANGUAGE sql
STABLE
AS $$
    SELECT NULLIF(current_setting('app.current_user_id', true), '')::uuid
$$;

CREATE OR REPLACE FUNCTION app.current_organization_id()
RETURNS uuid
LANGUAGE sql
STABLE
AS $$
    SELECT NULLIF(current_setting('app.current_organization_id', true), '')::uuid
$$;

CREATE TYPE membership_role AS ENUM ('OWNER', 'ADMIN', 'MEMBER');

CREATE TABLE users (
    id uuid PRIMARY KEY,
    email varchar(320) NOT NULL UNIQUE,
    display_name varchar(120) NOT NULL,
    password_hash varchar(255) NOT NULL,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL
);

CREATE TABLE organizations (
    id uuid PRIMARY KEY,
    name varchar(120) NOT NULL,
    slug varchar(80) NOT NULL UNIQUE,
    created_by_user_id uuid NOT NULL REFERENCES users(id),
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL
);

CREATE TABLE memberships (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES users(id),
    organization_id uuid NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    role membership_role NOT NULL,
    active boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT uk_memberships_user_organization UNIQUE (user_id, organization_id)
);

CREATE INDEX idx_memberships_user_id ON memberships (user_id);
CREATE INDEX idx_memberships_organization_id ON memberships (organization_id);

ALTER TABLE organizations ENABLE ROW LEVEL SECURITY;
ALTER TABLE organizations FORCE ROW LEVEL SECURITY;

CREATE POLICY organizations_select_policy
ON organizations
FOR SELECT
USING (
    EXISTS (
        SELECT 1
        FROM memberships
        WHERE memberships.organization_id = organizations.id
          AND memberships.user_id = app.current_user_id()
          AND memberships.active = true
          AND (
              app.current_organization_id() IS NULL
              OR memberships.organization_id = app.current_organization_id()
          )
    )
);

CREATE POLICY organizations_insert_policy
ON organizations
FOR INSERT
WITH CHECK (true);

ALTER TABLE memberships ENABLE ROW LEVEL SECURITY;
ALTER TABLE memberships FORCE ROW LEVEL SECURITY;

CREATE POLICY memberships_select_policy
ON memberships
FOR SELECT
USING (
    user_id = app.current_user_id()
    AND active = true
    AND (
        app.current_organization_id() IS NULL
        OR organization_id = app.current_organization_id()
    )
);

CREATE POLICY memberships_insert_policy
ON memberships
FOR INSERT
WITH CHECK (true);
