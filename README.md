# TenantHub

TenantHub is a multi-tenant Spring Boot modular monolith with a React client. The current implementation includes JWT authentication, organization memberships, tenant-scoped projects and tasks, read-only API keys, audit events, project quotas, and Redis-backed rate limiting.

## Local development

Prerequisites: Java 21, Node.js 22, Docker with Compose, and a running Docker engine. From this directory, set unique values for the following environment variables before running `docker compose up --build`:

- `TENANTHUB_DB_PASSWORD`: runtime database password.
- `TENANTHUB_BOOTSTRAP_PASSWORD`: local PostgreSQL bootstrap administrator password.
- `TENANTHUB_MIGRATION_PASSWORD`: migration database password, different from the runtime password.
- `TENANTHUB_REDIS_PASSWORD`: Redis password.
- `TENANTHUB_JWT_SECRET`: random signing secret of at least 32 UTF-8 bytes.

The client is exposed at `http://127.0.0.1:5173`. This Compose setup is for local development and sends traffic over HTTP; use TLS for real deployments. PostgreSQL initialization scripts run only when the named volume is first created. Changing environment passwords later does not rotate existing database credentials.

The backend can be tested with `./mvnw test` on Linux/macOS or `.\mvnw.cmd test` on Windows. PostgreSQL integration tests use Testcontainers and require Docker. Set `TENANTHUB_TEST_REDIS_PORT` to the port of an isolated local Redis instance to enable the real Redis concurrency test. The frontend can be built with `npm ci` and `npm run build` inside `frontend`.

## Isolation and security

The selected organization is supplied in `X-Organization-Id` and verified against the authenticated user's active membership. Services apply role checks and tenant-scoped queries. PostgreSQL RLS uses transaction-local user and organization settings as a separate backstop. The application database role must not own protected tables or have `BYPASSRLS`; migration credentials must be kept separate. RLS settings are trusted assertions from the application, so this design does not protect against arbitrary SQL execution as the application role.

API keys are displayed once and stored as SHA-256 hashes. A key is bound to its creator and organization and currently allows only `GET` requests for projects and tasks. A revoked key or a creator who is no longer an active administrator loses access. Keys created before the tenant-bound key format was introduced must be replaced.

Rate limiting fails closed when Redis is unavailable. Login, registration, and API-key attempts are limited before credential verification using the direct peer address; behind a proxy, configure trusted client-IP handling at the ingress or all clients may share one limit. Never trust arbitrary forwarded headers. Organization name and slug are cached for one minute, but membership authorization and RLS visibility are checked against PostgreSQL on each request; the cache falls back to PostgreSQL when unavailable.

## Deployment status

Kubernetes manifests in `k8s` are templates with placeholder image references, hosts, and database/Redis addresses. Provision separate runtime and migration credentials, required Secrets, TLS, managed PostgreSQL and Redis, and an ingress controller before use. Apply migrations as a separate job before deploying API pods. These templates and the Docker images have not yet been verified in a target cluster; AWS deployment, complete membership administration, and broader production testing remain incomplete.

The Kubernetes template enables Redis TLS; provision a certificate trusted by the JVM and use a matching hostname. Configure the PostgreSQL JDBC URL with certificate and hostname verification (for example, `sslmode=verify-full` with the appropriate CA certificate mounted into the container). The example connection endpoints are placeholders and are not production security configuration. Local Compose uses plaintext only on its private development network.

`.github/workflows/deploy.yml` is a manually triggered EKS deployment workflow, not evidence of an existing deployment. It runs tests first, assumes an AWS role through GitHub OIDC, pushes SHA-tagged images to pre-existing ECR repositories, runs a uniquely named migration job, and then rolls out the API and frontend. Create a protected GitHub `production` environment with variables `AWS_REGION`, `AWS_DEPLOY_ROLE_ARN`, `EKS_CLUSTER`, `KUBE_NAMESPACE`, `API_REPOSITORY`, and `FRONTEND_REPOSITORY`. The namespace, `tenanthub-config` ConfigMap, `tenanthub-runtime` and `tenanthub-migration` Secrets, ingress, TLS certificate, databases, and registry repositories must already exist. The workflow deliberately does not apply the placeholder ConfigMap or ingress. Configure the IAM OIDC trust policy to restrict the repository and production environment, grant only the required ECR/EKS privileges, and enable ECR tag immutability. See [GitHub's AWS OIDC documentation](https://docs.github.com/en/actions/how-tos/secure-your-work/security-harden-deployments/oidc-in-aws) and [AWS ECR image-push documentation](https://docs.aws.amazon.com/AmazonECR/latest/userguide/docker-push-ecr-image.html).
