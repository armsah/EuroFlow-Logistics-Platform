# EuroFlow Automated Code Quality

## Quality gates

| Tool | Responsibility |
|---|---|
| Checkstyle | Java coding standards |
| JaCoCo | Java line coverage |
| JUnit and Mockito | Backend automated testing |
| Testcontainers | Infrastructure integration testing |
| Vitest and V8 | Frontend testing and coverage |
| ESLint | TypeScript static analysis |
| SonarQube | Static analysis and quality gates |
| GitLab CI | Automated quality enforcement |

## Verified backend baseline

| Module | Line coverage | Minimum |
|---|---:|---:|
| Event contracts | 99.47% | 80% |
| Order service | 87.02% | 80% |
| Inventory service | 85.97% | 80% |
| Shipment service | 87.25% | 80% |
| Aggregate | 87.88% | Informational |

All four modules satisfy the mandatory coverage threshold.

Additional outbox tests verify invalid configuration,
empty queues, retry scheduling, terminal failure handling,
batch limits and early termination.

No production classes are excluded from coverage.

## Backend verification

Run from the repository root:

    mvn -B -ntp -f backend/pom.xml clean verify
    ./scripts/validate-coverage.ps1

JaCoCo reports are generated under:

    backend/<module>/target/site/jacoco/

## Frontend verification

Run from frontend/euroflow-dashboard:

    npm run typecheck
    npm run lint
    npm run test:coverage
    npm run build:production
    npm audit --audit-level=high

Frontend LCOV reports are imported into SonarQube.

## SonarQube

The dedicated Docker Compose environment uses PostgreSQL
and persistent volumes.

The development server is exposed through localhost port 9000.

Project key: euroflow-logistics-platform.

Change the default administrator password before analysis.
Use a project-scoped analysis token.

The scanner waits for the configured quality gate result.

## GitLab CI integration

The sonarqube:quality job executes during the scan stage
before container publication.

Required CI variables:

- SONAR_HOST_URL
- SONAR_TOKEN

The analysis token must be masked and appropriately scoped.
The GitLab runner must be able to reach the SonarQube server.

Compiled Java classes, test results and coverage reports
are transferred through CI artifacts.

Community edition branch and merge-request analysis
capabilities must be checked before enabling those workflows.

## Security and reproducibility

Credentials, generated reports and scanner caches must
remain outside version control.

Container tags should be pinned to verified immutable
references for production reproducibility.

Quality thresholds must not be reduced to bypass failures.

Local quality verification and actual GitLab runner
execution are separate validation activities.
