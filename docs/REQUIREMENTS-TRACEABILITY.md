# Technical Requirements Traceability

| Capability | Implementation | Verification |
|---|---|---|
| Java development | Java 21 | Maven verification |
| Spring Boot | Three domain microservices | 596 backend tests passed |
| REST APIs | Orders, inventory, shipments | API and system tests |
| Angular | Standalone dashboard | Automated frontend tests |
| TypeScript and CSS | Dashboard components and services | Type checking and linting |
| PostgreSQL | JPA, Flyway, separate databases | Integration and AKS verification |
| Apache Kafka | Versioned domain events | Distributed workflow tests |
| Distributed systems | Outbox, inbox, saga | Integration and resilience tests |
| Business automation | Logistics fulfillment | Authenticated E2E workflow |
| OAuth 2.0 and OIDC | Microsoft Entra ID | Live authentication verification |
| RBAC | Roles and delegated permissions | Security tests |
| Multi-tenancy | Authenticated tenant isolation | Backend security tests |
| Docker | Four application images | Local integrated deployment |
| Kubernetes | Restricted workloads | Manifest and AKS verification |
| Helm | Portable application chart | Rendering and connectivity tests |
| Terraform | Azure and AWS modules | Static validation |
| Azure | AKS, ACR, PostgreSQL | Live deployment verified |
| AWS | EKS, ECR, RDS | Live deployment pending |
| GitLab CI/CD | Six-stage pipeline | Remote execution pending |
| Prometheus | Metrics and alerting | Local monitoring verification |
| Grafana | Operational dashboards | Local verification |
| OpenTelemetry | Distributed tracing | Cross-service trace verification |
| Tempo | Trace storage | Local verification |
| Loki | Centralized logging | Local verification |
| JUnit and Mockito | Automated backend tests | 596 tests passed |
| Testcontainers | Integration dependencies | Maven verification |
| Playwright | Public and authenticated E2E | Live AKS verification |
| k6 | Smoke, load and stress profiles | Performance documentation |
| Resilience | Controlled outage scenarios | Six scenarios passed |
| Gitleaks | Source and history scanning | Sanitized history passed |
| Trivy | Images and infrastructure | Four application images passed |
| OWASP | Dependency-Check gate | Blocked by NVD authentication |
| SonarQube | Quality analysis | Earlier local quality gate passed |

## Evidence Interpretation

Verification results refer to the executions documented in this
repository. They do not automatically establish that every test
was repeated against the final release revision.

AWS runtime execution, complete GitLab pipeline execution and
OWASP verification remain outstanding.
