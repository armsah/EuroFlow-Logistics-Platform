# Angular Production Containerization

## Architecture

Angular production assets are compiled using Node.js 24 and
served by an unprivileged NGINX runtime container.

The runtime image excludes Node.js, npm and Angular build tooling.

## Container configuration

| Property | Value |
|---|---|
| Image | euroflow/dashboard:0.1.0 |
| Build environment | Node.js 24 Alpine |
| Runtime | Unprivileged NGINX Alpine |
| Container port | 8080 |
| Runtime UID | 101 |
| Runtime GID | 101 |
| Health endpoint | /healthz |

## Reverse proxy routing

| API route | Internal upstream |
|---|---|
| /api/v1/orders | order-service:8081 |
| /api/v1/inventory | inventory-service:8083 |
| /api/v1/shipments | shipment-service:8084 |

NGINX preserves request paths, query parameters and authorization
headers. Unknown API routes return HTTP 404 rather than Angular HTML.

Docker DNS resolves backend service names at request time.

## Runtime authentication configuration

The container requires the following environment variables:

- ENTRA_TENANT_ID
- ENTRA_SPA_CLIENT_ID
- ENTRA_API_CLIENT_ID

All three values must be valid UUIDs.

The startup script generates /tmp/euroflow/auth-config.json.
NGINX exposes this configuration at /auth-config.json with
a no-store cache policy.

Authentication configuration is not embedded in the image.
The application uses public OAuth client identifiers and does
not require a client secret.

## Security controls

- Non-root runtime.
- Multi-stage image build.
- Build context exclusions.
- Runtime configuration validation.
- Security response headers.
- Restricted request body size.
- Read-only root filesystem compatibility using writable /tmp.
- Linux capability removal.
- No-new-privileges compatibility.
- No Node.js or npm in the runtime image.

## Build command

From frontend/euroflow-dashboard:

    docker build -t euroflow/dashboard:0.1.0 .

## Validation strategy

- TypeScript compilation.
- ESLint validation.
- Angular regression tests.
- Production bundle compilation.
- npm dependency security audits.
- NGINX syntax validation.
- Runtime UID and GID verification.
- Missing and malformed configuration rejection.
- SPA route smoke tests.
- Static asset availability.
- Runtime authentication configuration validation.
- Security header verification.
- Unknown API and static resource handling.
- Backend-unavailable reverse proxy isolation.

## Known limitations

- Full authenticated reverse proxy integration requires the
  backend services and shared Docker Compose network.
- Microsoft Entra ID redirect URIs must match the deployed origin.
- TLS termination is delegated to the deployment ingress.
- Content Security Policy requires deployment-specific validation.
- Base image tags are not yet pinned to immutable digests.
- Container vulnerability scanning is handled separately.
- The frontend health endpoint verifies NGINX availability,
  not backend service readiness.
