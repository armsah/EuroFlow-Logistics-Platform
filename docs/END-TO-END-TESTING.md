# EuroFlow End-to-End System Testing

## Technology stack

- Playwright and Chromium
- TypeScript
- Microsoft Entra ID and JWT authentication
- REST API integration testing
- Docker Compose
- Apache Kafka
- GitLab CI

## Automated test coverage

| Category | Tests |
|---|---:|
| Browser smoke tests | 6 |
| API security and gateway tests | 14 |
| Authenticated workflow tests | 2 |
| Total | 22 |

## Browser validation

- Application shell and login interface
- JavaScript runtime errors
- Runtime authentication configuration
- Mobile viewport compatibility
- Browser refresh

## API security validation

- Anonymous request rejection
- Invalid bearer token rejection
- Unauthorized write rejection
- Anonymous requests with forged tenant headers
- Unknown API route handling
- Dashboard health endpoint

## Authenticated logistics workflow

The automated workflow validates:

1. Authorized access to all three microservices.
2. Inventory creation with 100 units.
3. Order creation with a unique customer reference.
4. Kafka-driven inventory reservation of five units.
5. Automatic shipment creation.
6. Shipment preparation and dispatch.
7. Shipment delivery.
8. Eventual order status synchronization.
9. Final inventory consistency: 95 total, zero reserved,
   and 95 available units.

## Verified authenticated execution

- Tests passed: 2 of 2
- Complete logistics workflow: 10.5 seconds
- Total execution duration: 11.2 seconds
- Environment: local Docker Compose
- Authentication: Microsoft Entra API access token

These durations represent a functional test run, not a
performance benchmark.

## Local execution

Start the application:

    docker compose --profile postgres up -d --wait

Install browser dependencies:

    cd frontend/euroflow-dashboard
    npm ci
    npx playwright install chromium

Run public tests from the repository root:

    ./scripts/validate-e2e.ps1

Run public and authenticated tests:

    ./scripts/validate-e2e.ps1 -Authenticated

Authenticated tests require a valid API access token with
appropriate read and write permissions.

Tokens must never be committed or shared in test reports.

## Test artifacts

Playwright generates HTML and JUnit reports under:

    frontend/euroflow-dashboard/playwright-report/
    frontend/euroflow-dashboard/test-results/

Generated artifacts and authentication state are excluded
from Git.

## GitLab CI integration

The e2e:system job runs during the scan stage.

Configure E2E_BASE_URL with a dedicated test environment
reachable from the GitLab runner.

The public E2E suite is mandatory for this job.

The authenticated workflow is executed locally on demand.

## Test data and limitations

Authenticated tests create uniquely named inventory records,
orders and shipments. Test records are retained.

Execute authenticated tests only against dedicated development
or test environments.

Interactive Entra login and MFA are not automated.

Cancellation, delivery retry and authenticated browser UI
workflows are outside the current automated E2E scope.

The GitLab job targets an externally configured environment.
It does not deploy or verify the exact application revision
under test.

Actual remote GitLab execution remains unverified.
