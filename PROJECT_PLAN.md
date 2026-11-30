# TenantHub implementation plan

Status reflects the local working tree, not a production deployment.

## Implemented foundation

- JWT authentication, organization membership, request tenant context, and PostgreSQL RLS for organization and membership reads.
- Project creation and listing with application role checks, tenant-scoped queries, and PostgreSQL RLS.
- Integration tests for registration, tenant resolution, cross-tenant reads and writes, and bootstrap RLS.
- Owner-managed membership additions, role changes, deactivation and restoration; tenant-scoped task creation and status updates.
- Read-only API-key authentication, transactional audit events, a concurrent project quota, Redis rate limiting and organization metadata caching.
- React client, local Compose setup, Kubernetes templates, and CI workflow. These are implemented but not verified as an AWS deployment.

## Remaining work

1. Complete coverage for concurrent registration, connection reuse, revocation, all RBAC paths, and cross-tenant operations.
2. Complete membership administration and operational requirements, including safe ownership transfer and explicit invitation semantics.
3. Verify container builds, local orchestration, Kubernetes resources, secret handling, probes, scaling, and recovery in target environments.
4. Provision and validate AWS infrastructure and automated deployment before claiming an AWS deployment.

## Acceptance criteria

Each tenant-owned feature must validate membership and permission, scope repository operations, enforce RLS with a non-superuser runtime role, and include cross-tenant read and write tests. Never store plaintext API keys or production credentials in the repository. Deployment is complete only after infrastructure, migrations, probes, scaling, and recovery have been exercised in the target environment.
